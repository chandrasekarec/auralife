package com.auralife.api.service;

import com.auralife.api.dto.AdminContactMessageResponse;
import com.auralife.api.dto.AdminAnalyticsResponse;
import com.auralife.api.dto.PracticeSettingsRequest;
import com.auralife.api.dto.AdminCustomerResponse;
import com.auralife.api.dto.AdminDashboardResponse;
import com.auralife.api.dto.AdminHealerResponse;
import com.auralife.api.dto.AdminSessionResponse;
import com.auralife.api.dto.ContactMessageStatusUpdateRequest;
import com.auralife.api.dto.PageResponse;
import com.auralife.api.dto.SessionStatusUpdateRequest;
import com.auralife.api.entity.TherapySessionStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.time.IndiaTime;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminWorkspaceService {
    private static final int MAX_PAGE_SIZE = 100;
    private final JdbcTemplate jdbcTemplate;

    public AdminWorkspaceService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public AdminDashboardResponse dashboard() {
        return jdbcTemplate.queryForObject("""
            SELECT
              (SELECT count(*) FROM auralife.customers) AS customers,
              (SELECT count(*) FROM auralife.appointments WHERE status = 'PENDING') AS pending_appointments,
              (SELECT count(*) FROM auralife.appointments WHERE status IN ('CONFIRMED', 'RESCHEDULED')) AS confirmed_appointments,
              (SELECT count(*) FROM auralife.therapy_sessions WHERE status = 'COMPLETED') AS completed_sessions,
              (SELECT count(*) FROM auralife.contact_messages WHERE status <> 'CLOSED') AS open_contact_messages
            """, (rs, row) -> new AdminDashboardResponse(
                rs.getLong("customers"), rs.getLong("pending_appointments"),
                rs.getLong("confirmed_appointments"), rs.getLong("completed_sessions"),
                rs.getLong("open_contact_messages")
            ));
    }

    @Transactional
    public Map<String, Object> updatePracticeSettings(PracticeSettingsRequest request) {
        if (request.leadDailyCapacity() != null
            && (request.leadDailyCapacity() < 10 || request.leadDailyCapacity() > 15)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LEAD_CAPACITY",
                "Lead practitioner daily capacity must be between 10 and 15.");
        }
        upsertSetting("active_session_rate", request.activeSessionRate().toPlainString());
        upsertSetting("maintenance_session_rate", request.maintenanceSessionRate().toPlainString());
        if (request.leadDailyCapacity() != null) {
            upsertSetting("lead_daily_capacity", request.leadDailyCapacity().toString());
        }
        return practiceSettings();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> practiceSettings() {
        BigDecimal active = settingAmount("active_session_rate", "300");
        BigDecimal maintenance = settingAmount("maintenance_session_rate", "250");
        Integer leadCapacity = jdbcTemplate.queryForObject(
            "SELECT COALESCE((SELECT value::int FROM auralife.practice_settings WHERE key = 'lead_daily_capacity'), 10)",
            Integer.class
        );
        return Map.of(
            "activeSessionRate", active,
            "maintenanceSessionRate", maintenance,
            "leadDailyCapacity", leadCapacity
        );
    }

    @Transactional
    public void blockHoliday(LocalDate date, String reason) {
        jdbcTemplate.update("""
            INSERT INTO auralife.holiday_dates (holiday_date, reason)
            VALUES (?, ?)
            ON CONFLICT (holiday_date) DO UPDATE SET reason = excluded.reason
            """, date, reason);
    }

    @Transactional
    public void unblockHoliday(LocalDate date) {
        jdbcTemplate.update("DELETE FROM auralife.holiday_dates WHERE holiday_date = ?", date);
    }

    @Transactional
    public Map<String, Object> startNewCaseEpisode(
        UUID customerId,
        UUID healerId,
        String primaryAilment,
        String complexityTag
    ) {
        if (healerId != null) {
            Integer healerCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM auralife.healers WHERE id = ? AND active = true",
                Integer.class,
                healerId
            );
            if (healerCount == null || healerCount == 0) {
                throw new ApiException(HttpStatus.NOT_FOUND, "ACTIVE_HEALER_NOT_FOUND",
                    "Active healer was not found.");
            }
        }
        jdbcTemplate.update("""
            UPDATE auralife.case_episodes
            SET status = 'ARCHIVED', completion_date = current_date, updated_at = now()
            WHERE customer_id = ? AND status = 'ACTIVE'
            """, customerId);

        String caseRef = "CASE-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        UUID episodeId = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.case_episodes
              (customer_id, case_ref, healer_id, primary_ailment, complexity_tag, status, start_date)
            VALUES (?, ?, ?, ?, ?, 'ACTIVE', current_date)
            RETURNING id
            """, UUID.class,
            customerId,
            caseRef,
            healerId,
            primaryAilment,
            (complexityTag == null || complexityTag.isBlank()) ? "SIMPLE_PHYSICAL" : complexityTag
        );
        return Map.of("id", episodeId, "caseRef", caseRef);
    }

    private void upsertSetting(String key, String value) {
        jdbcTemplate.update("""
            INSERT INTO auralife.practice_settings (key, value)
            VALUES (?, ?)
            ON CONFLICT (key) DO UPDATE SET value = excluded.value, updated_at = now()
            """, key, value);
    }

    private BigDecimal settingAmount(String key, String fallback) {
        String value = jdbcTemplate.queryForObject(
            "SELECT COALESCE((SELECT value FROM auralife.practice_settings WHERE key = ?), ?)",
            String.class,
            key,
            fallback
        );
        try {
            return new BigDecimal(value);
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INVALID_PRACTICE_SETTING",
                "A practice pricing setting is invalid.");
        }
    }

    @Transactional(readOnly = true)
    public AdminAnalyticsResponse analytics(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ANALYTICS_RANGE",
                "The end date must be on or after the start date.");
        }
        BigDecimal today = paidAmount(
            "WHERE p.status = 'PAID' AND date(p.paid_at) = current_date");
        BigDecimal thisWeek = paidAmount(
            "WHERE p.status = 'PAID' AND p.paid_at >= date_trunc('week', now())");
        BigDecimal thisMonth = paidAmount(
            "WHERE p.status = 'PAID' AND p.paid_at >= date_trunc('month', now())");
        BigDecimal activePackages = paidAmount(
            "WHERE p.status = 'PAID' AND hp.maintenance_plan IS NULL");
        BigDecimal maintenancePlans = paidAmount(
            "WHERE p.status = 'PAID' AND hp.maintenance_plan IS NOT NULL");
        BigDecimal pendingBalance = jdbcTemplate.queryForObject(
            "SELECT COALESCE(sum(amount), 0) FROM auralife.payments WHERE status = 'PENDING'",
            BigDecimal.class);

        Long trialAttendees = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.appointments WHERE booking_type = 'THURSDAY_CAMP' AND status = 'COMPLETED'",
            Long.class);
        Long conversions = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.healing_plans WHERE lifecycle_stage <> 'INITIAL'",
            Long.class);
        Long maintenanceTransitions = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.healing_plans WHERE maintenance_plan IS NOT NULL",
            Long.class);
        Long newEpisodes = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.case_episodes WHERE start_date BETWEEN ? AND ?",
            Long.class, from, to);

        List<AdminAnalyticsResponse.HealerWorkload> workload = jdbcTemplate.query("""
            SELECT h.display_name,
                   count(ts.id) FILTER (WHERE ts.status = 'COMPLETED'
                     AND date(ts.actual_end_at) BETWEEN ? AND ?) AS range_sessions,
                   count(ts.id) FILTER (WHERE ts.status = 'COMPLETED') AS lifetime_sessions
            FROM auralife.healers h
            LEFT JOIN auralife.appointments a ON a.healer_id = h.id
            LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
            WHERE h.active = true
            GROUP BY h.id, h.display_name
            ORDER BY h.display_name
            """, (rs, row) -> new AdminAnalyticsResponse.HealerWorkload(
                rs.getString("display_name"), rs.getLong("range_sessions"), rs.getLong("lifetime_sessions")
            ), from, to);

        BigDecimal averageRelief = jdbcTemplate.queryForObject("""
            SELECT COALESCE(avg(
              CASE WHEN vf.discomfort_scores IS NOT NULL THEN vf.discomfort_average END
            ), 0)
            FROM auralife.voice_feedback vf
            """, BigDecimal.class);
        Long feedbackCount = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.voice_feedback", Long.class);

        return new AdminAnalyticsResponse(
            new AdminAnalyticsResponse.RevenueSummary(
                today, thisWeek, thisMonth, activePackages, maintenancePlans, pendingBalance),
            new AdminAnalyticsResponse.JourneySummary(
                trialAttendees, conversions, maintenanceTransitions, newEpisodes),
            workload,
            new AdminAnalyticsResponse.ClinicalOutcomeSummary(
                averageRelief == null ? BigDecimal.ZERO : averageRelief,
                feedbackCount,
                BigDecimal.valueOf(50))
        );
    }

    private BigDecimal paidAmount(String condition) {
        BigDecimal value = jdbcTemplate.queryForObject(
            "SELECT COALESCE(sum(p.amount), 0) FROM auralife.payments p "
                + "LEFT JOIN auralife.healing_plans hp ON hp.id = p.healing_plan_id "
                + condition,
            BigDecimal.class);
        return value == null ? BigDecimal.ZERO : value;
    }

    @Transactional(readOnly = true)
    public List<AdminHealerResponse> activeHealers() {
        return jdbcTemplate.query("""
            SELECT id, display_name
            FROM auralife.healers
            WHERE active = true
            ORDER BY display_name
            """, (rs, row) -> new AdminHealerResponse(
            rs.getObject("id", UUID.class), rs.getString("display_name"), IndiaTime.ZONE_ID
        ));
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminCustomerResponse> customers(int page, int size) {
        PageRequest request = pageRequest(page, size);
        Long total = jdbcTemplate.queryForObject("SELECT count(*) FROM auralife.customers", Long.class);
        List<AdminCustomerResponse> content = jdbcTemplate.query("""
            SELECT c.id, c.full_name, c.phone_e164, COALESCE(c.guest_email, u.email) AS email,
                   c.created_at, count(a.id) AS appointment_count
            FROM auralife.customers c
            LEFT JOIN auralife.users u ON u.id = c.user_id
            LEFT JOIN auralife.appointments a ON a.customer_id = c.id
            GROUP BY c.id, c.full_name, c.phone_e164, c.guest_email, u.email, c.created_at
            ORDER BY c.created_at DESC
            LIMIT ? OFFSET ?
            """, (rs, row) -> new AdminCustomerResponse(
                rs.getObject("id", UUID.class), rs.getString("full_name"), rs.getString("phone_e164"),
                rs.getString("email"), rs.getTimestamp("created_at").toInstant(),
                rs.getLong("appointment_count")
            ), request.getPageSize(), request.getOffset());
        return new PageResponse<>(content, request.getPageNumber(), request.getPageSize(), total,
            (int) Math.ceil((double) total / request.getPageSize()));
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminSessionResponse> sessions(int page, int size) {
        PageRequest request = pageRequest(page, size);
        Long total = jdbcTemplate.queryForObject("SELECT count(*) FROM auralife.therapy_sessions", Long.class);
        List<AdminSessionResponse> content = jdbcTemplate.query("""
            SELECT s.id, s.appointment_id, s.status, s.actual_start_at, s.actual_end_at,
                   s.duration_minutes, c.full_name AS customer_name, p.slug AS program_slug
            FROM auralife.therapy_sessions s
            JOIN auralife.appointments a ON a.id = s.appointment_id
            JOIN auralife.customers c ON c.id = a.customer_id
            JOIN auralife.programs p ON p.id = a.program_id
            ORDER BY s.created_at DESC
            LIMIT ? OFFSET ?
            """, (rs, row) -> new AdminSessionResponse(
                rs.getObject("id", UUID.class), rs.getObject("appointment_id", UUID.class),
                TherapySessionStatus.valueOf(rs.getString("status")),
                offsetDateTime(rs.getObject("actual_start_at")),
                offsetDateTime(rs.getObject("actual_end_at")),
                shortValue(rs.getObject("duration_minutes")),
                rs.getString("customer_name"), rs.getString("program_slug")
            ), request.getPageSize(), request.getOffset());
        return new PageResponse<>(content, request.getPageNumber(), request.getPageSize(), total,
            (int) Math.ceil((double) total / request.getPageSize()));
    }

    @Transactional
    public AdminSessionResponse updateSessionStatus(
        UUID sessionId,
        SessionStatusUpdateRequest request,
        UUID actorId
    ) {
        AdminSessionResponse current = jdbcTemplate.query("""
            SELECT s.id, s.appointment_id, s.status, s.actual_start_at, s.actual_end_at,
                   s.duration_minutes, c.full_name AS customer_name, p.slug AS program_slug
            FROM auralife.therapy_sessions s
            JOIN auralife.appointments a ON a.id = s.appointment_id
            JOIN auralife.customers c ON c.id = a.customer_id
            JOIN auralife.programs p ON p.id = a.program_id
            WHERE s.id = ?
            FOR UPDATE OF s
            """, (rs, row) -> new AdminSessionResponse(
                rs.getObject("id", UUID.class), rs.getObject("appointment_id", UUID.class),
                TherapySessionStatus.valueOf(rs.getString("status")),
                offsetDateTime(rs.getObject("actual_start_at")),
                offsetDateTime(rs.getObject("actual_end_at")),
                shortValue(rs.getObject("duration_minutes")),
                rs.getString("customer_name"), rs.getString("program_slug")
            ), sessionId).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session was not found."));
        ensureSessionTransition(current.status(), request.status());
        OffsetDateTime now = OffsetDateTime.now(IndiaTime.ZONE);
        OffsetDateTime start = request.status() == TherapySessionStatus.IN_PROGRESS && current.actualStartAt() == null
            ? now : current.actualStartAt();
        OffsetDateTime end = request.status() == TherapySessionStatus.COMPLETED
            || request.status() == TherapySessionStatus.MISSED ? now : current.actualEndAt();
        jdbcTemplate.update("""
            UPDATE auralife.therapy_sessions
            SET status = ?, actual_start_at = ?, actual_end_at = ?, updated_at = now()
            WHERE id = ?
            """, request.status().name(), start, end, sessionId);
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (actor_user_id, action, resource_type, resource_id, metadata)
            VALUES (?, 'SESSION_STATUS_UPDATED', 'THERAPY_SESSION', ?, jsonb_build_object('status', ?))
            """, actorId, sessionId, request.status().name());
        return new AdminSessionResponse(
            current.id(), current.appointmentId(), request.status(), start, end,
            current.durationMinutes(), current.customerName(), current.programSlug()
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminContactMessageResponse> contactMessages(int page, int size) {
        PageRequest request = pageRequest(page, size);
        Long total = jdbcTemplate.queryForObject("SELECT count(*) FROM auralife.contact_messages", Long.class);
        List<AdminContactMessageResponse> content = jdbcTemplate.query("""
            SELECT id, sender_name, sender_email, message, status, created_at
            FROM auralife.contact_messages
            ORDER BY created_at DESC
            LIMIT ? OFFSET ?
            """, (rs, row) -> new AdminContactMessageResponse(
                rs.getObject("id", UUID.class), rs.getString("sender_name"), rs.getString("sender_email"),
                rs.getString("message"), rs.getString("status"), rs.getTimestamp("created_at").toInstant()
            ), request.getPageSize(), request.getOffset());
        return new PageResponse<>(content, request.getPageNumber(), request.getPageSize(), total,
            (int) Math.ceil((double) total / request.getPageSize()));
    }

    @Transactional
    public AdminContactMessageResponse updateContactMessageStatus(
        UUID messageId,
        ContactMessageStatusUpdateRequest request,
        UUID actorId
    ) {
        int updated = jdbcTemplate.update("""
            UPDATE auralife.contact_messages SET status = ?, updated_at = now() WHERE id = ?
            """, request.status(), messageId);
        if (updated == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CONTACT_MESSAGE_NOT_FOUND", "Contact message was not found.");
        }
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (actor_user_id, action, resource_type, resource_id, metadata)
            VALUES (?, 'CONTACT_MESSAGE_STATUS_UPDATED', 'CONTACT_MESSAGE', ?, jsonb_build_object('status', ?))
            """, actorId, messageId, request.status());
        return jdbcTemplate.queryForObject("""
            SELECT id, sender_name, sender_email, message, status, created_at
            FROM auralife.contact_messages WHERE id = ?
            """, (rs, row) -> new AdminContactMessageResponse(
                rs.getObject("id", UUID.class), rs.getString("sender_name"), rs.getString("sender_email"),
                rs.getString("message"), rs.getString("status"), rs.getTimestamp("created_at").toInstant()
            ), messageId);
    }

    private PageRequest pageRequest(int page, int size) {
        if (page < 0 || size < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Page must be non-negative and size must be positive.");
        }
        return PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE));
    }

    private OffsetDateTime offsetDateTime(Object value) {
        if (value == null) return null;
        if (value instanceof OffsetDateTime dateTime) return IndiaTime.normalize(dateTime);
        if (value instanceof Timestamp timestamp) return IndiaTime.atOffset(timestamp.toInstant());
        throw new IllegalStateException("Unsupported database timestamp value.");
    }

    static Short shortValue(Object value) {
        if (value == null) return null;
        if (value instanceof Number number) return number.shortValue();
        throw new IllegalStateException("Unsupported database duration value.");
    }

    private void ensureSessionTransition(TherapySessionStatus current, TherapySessionStatus requested) {
        boolean allowed = switch (current) {
            case SCHEDULED -> requested == TherapySessionStatus.IN_PROGRESS
                || requested == TherapySessionStatus.CANCELLED || requested == TherapySessionStatus.MISSED;
            case IN_PROGRESS -> requested == TherapySessionStatus.COMPLETED || requested == TherapySessionStatus.MISSED;
            case COMPLETED, MISSED, CANCELLED -> false;
        };
        if (!allowed) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_SESSION_TRANSITION",
                "The session cannot transition from " + current + " to " + requested + ".");
        }
    }
}
