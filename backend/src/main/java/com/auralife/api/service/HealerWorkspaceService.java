package com.auralife.api.service;

import com.auralife.api.dto.HealerDailyScheduleResponse;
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
}
