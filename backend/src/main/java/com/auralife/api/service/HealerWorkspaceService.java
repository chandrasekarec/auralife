package com.auralife.api.service;

import com.auralife.api.dto.HealerDailyScheduleResponse;
import com.auralife.api.dto.CaseProgressNoteRequest;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.HealerRepository;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HealerWorkspaceService {
    private final HealerRepository healerRepository;
    private final JdbcTemplate jdbcTemplate;

    public HealerWorkspaceService(
        HealerRepository healerRepository,
        JdbcTemplate jdbcTemplate
    ) {
        this.healerRepository = healerRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> schedule(UUID userId, LocalDate date) {
        UUID healerId = healerRepository.findByUserId(userId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND",
                "No active healer profile is linked to this login."
            ))
            .getId();
        OffsetDateTime from = date.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime to = date.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();

        List<HealerDailyScheduleResponse> appointments = jdbcTemplate.query("""
            SELECT a.id, a.booking_reference, c.full_name, c.phone_e164,
                   a.session_type, a.preferred_time_slot, a.healing_purpose,
                   a.client_photo_url, a.scheduled_start_at, a.scheduled_end_at, a.status
            FROM auralife.appointments a
            JOIN auralife.customers c ON c.id = a.customer_id
            WHERE a.healer_id = ?
              AND a.scheduled_start_at >= ? AND a.scheduled_start_at < ?
              AND a.status IN ('CONFIRMED', 'RESCHEDULED', 'COMPLETED')
            ORDER BY a.scheduled_start_at
            """, (rs, row) -> new HealerDailyScheduleResponse(
                rs.getObject("id", UUID.class),
                rs.getString("booking_reference"),
                rs.getString("full_name"),
                rs.getString("phone_e164"),
                rs.getString("session_type"),
                rs.getString("preferred_time_slot"),
                rs.getString("healing_purpose"),
                rs.getString("client_photo_url"),
                rs.getObject("scheduled_start_at", OffsetDateTime.class),
                rs.getObject("scheduled_end_at", OffsetDateTime.class),
                rs.getString("status")
            ), healerId, from, to);

        Long dailyCompleted = jdbcTemplate.queryForObject("""
            SELECT count(*)
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id = ts.appointment_id
            WHERE a.healer_id = ?
              AND ts.status = 'COMPLETED'
              AND date(ts.actual_end_at) = ?
            """, Long.class, healerId, date);
        Long lifetimeCompleted = jdbcTemplate.queryForObject("""
            SELECT count(*)
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id = ts.appointment_id
            WHERE a.healer_id = ? AND ts.status = 'COMPLETED'
            """, Long.class, healerId);

        return Map.of(
            "date", date,
            "dailyCompleted", dailyCompleted == null ? 0L : dailyCompleted,
            "lifetimeCompleted", lifetimeCompleted == null ? 0L : lifetimeCompleted,
            "appointments", appointments
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> assignedCases(UUID userId) {
        UUID healerId = healerRepository.findByUserId(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND", "No active healer profile is linked to this login."))
            .getId();
        return jdbcTemplate.query("""
            SELECT ce.id, ce.case_ref, ce.title, ce.status, ce.priority, ce.start_date,
                   c.full_name AS customer_name, wc.name AS category_name
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id = ce.customer_id
            LEFT JOIN auralife.wellness_categories wc ON wc.id = ce.wellness_category_id
            WHERE EXISTS (
              SELECT 1 FROM auralife.case_assignment_history cah
              WHERE cah.case_episode_id = ce.id
                AND cah.healer_id = ? AND cah.unassigned_at IS NULL
            )
            ORDER BY ce.updated_at DESC
            """, (rs, row) -> {
                Map<String, Object> item = new java.util.LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("caseRef", rs.getString("case_ref"));
                item.put("title", rs.getString("title"));
                item.put("status", rs.getString("status"));
                item.put("priority", rs.getString("priority"));
                item.put("startDate", rs.getObject("start_date", java.time.LocalDate.class));
                item.put("customerName", rs.getString("customer_name"));
                item.put("category", rs.getString("category_name"));
                return item;
            }, healerId);
    }

    @Transactional
    public Map<String, Object> addAssignedCaseProgress(UUID userId, UUID caseId, CaseProgressNoteRequest request) {
        UUID healerId = healerRepository.findByUserId(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND", "No active healer profile is linked to this login."))
            .getId();
        Integer authorized = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM auralife.case_assignment_history
            WHERE case_episode_id = ? AND healer_id = ? AND unassigned_at IS NULL
            """, Integer.class, caseId, healerId);
        if (authorized == null || authorized == 0) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CASE_NOT_ASSIGNED",
                "This healer is not authorized to access the case.");
        }
        String noteType = org.springframework.util.StringUtils.hasText(request.noteType())
            ? request.noteType() : "PROGRESS";
        UUID noteId = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.case_notes(
              case_episode_id, author_id, note_type, content,
              shared_with_customer, session_observation)
            VALUES (?, ?, ?, ?, ?, ?)
            RETURNING id
            """, UUID.class, caseId, userId, noteType, request.content().trim(),
            request.sharedWithCustomer(), request.sessionObservation());
        jdbcTemplate.update("""
            INSERT INTO auralife.case_timeline(
              case_episode_id, event_type, title, description, actor_user_id)
            VALUES (?, 'PROGRESS_UPDATE', 'Progress update',
                    'An authorized healer recorded a case progress update.', ?)
            """, caseId, userId);
        return Map.of("id", noteId, "caseEpisodeId", caseId,
            "noteType", noteType, "sharedWithCustomer", request.sharedWithCustomer());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> customerCaseSummary(UUID userId, UUID customerId) {
        UUID healerId = healerRepository.findByUserId(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND", "No active healer profile is linked to this login."))
            .getId();
        Integer customerCount = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.customers WHERE id = ?", Integer.class, customerId);
        if (customerCount == null || customerCount == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND", "Customer was not found.");
        }
        Map<String, Object> totals = jdbcTemplate.queryForMap("""
            SELECT
              count(*) FILTER (
                WHERE EXISTS (
                  SELECT 1 FROM auralife.case_assignment_history cah
                  WHERE cah.case_episode_id = ce.id
                    AND cah.healer_id = ? AND cah.unassigned_at IS NULL
                )
              )::bigint AS total,
              count(*) FILTER (
                WHERE ce.status = 'ACTIVE' AND EXISTS (
                  SELECT 1 FROM auralife.case_assignment_history cah
                  WHERE cah.case_episode_id = ce.id
                    AND cah.healer_id = ? AND cah.unassigned_at IS NULL
                )
              )::bigint AS active,
              count(*) FILTER (
                WHERE ce.status IN ('DRAFT', 'PENDING_REVIEW') AND EXISTS (
                  SELECT 1 FROM auralife.case_assignment_history cah
                  WHERE cah.case_episode_id = ce.id
                    AND cah.healer_id = ? AND cah.unassigned_at IS NULL
                )
              )::bigint AS pending,
              count(*) FILTER (
                WHERE ce.status = 'ON_HOLD' AND EXISTS (
                  SELECT 1 FROM auralife.case_assignment_history cah
                  WHERE cah.case_episode_id = ce.id
                    AND cah.healer_id = ? AND cah.unassigned_at IS NULL
                )
              )::bigint AS on_hold,
              count(*) FILTER (
                WHERE ce.status = 'COMPLETED' AND EXISTS (
                  SELECT 1 FROM auralife.case_assignment_history cah
                  WHERE cah.case_episode_id = ce.id
                    AND cah.healer_id = ? AND cah.unassigned_at IS NULL
                )
              )::bigint AS completed,
              count(*) FILTER (
                WHERE ce.status = 'CANCELLED' AND EXISTS (
                  SELECT 1 FROM auralife.case_assignment_history cah
                  WHERE cah.case_episode_id = ce.id
                    AND cah.healer_id = ? AND cah.unassigned_at IS NULL
                )
              )::bigint AS cancelled
            FROM auralife.case_episodes ce
            WHERE ce.customer_id = ?
            """, healerId, healerId, healerId, healerId, healerId, healerId, customerId);
        return Map.of("totals", totals);
    }
}
