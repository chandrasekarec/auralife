package com.auralife.api.service;

import com.auralife.api.exception.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class SessionLimitPolicy {
    static final int MAX_CASE_SESSIONS = 18;

    private final JdbcTemplate jdbcTemplate;

    public SessionLimitPolicy(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public int caseEntitlement(UUID caseId) {
        Integer entitlement = jdbcTemplate.queryForObject("""
            SELECT COALESCE(NULLIF(p.session_count, 0), ?)
            FROM auralife.case_episodes ce
            LEFT JOIN auralife.healing_plans hp ON hp.case_episode_id = ce.id
            LEFT JOIN auralife.programs p ON p.id = COALESCE(ce.program_id, hp.program_id)
            WHERE ce.id = ?
            ORDER BY hp.updated_at DESC
            LIMIT 1
            """, Integer.class, MAX_CASE_SESSIONS, caseId);
        if (entitlement == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", "Case was not found.");
        }
        return Math.min(MAX_CASE_SESSIONS, entitlement);
    }

    public int nextSessionNumber(UUID caseId, int entitlement) {
        Integer count = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id = ts.appointment_id
            WHERE ts.case_episode_id = ? AND a.booking_type <> 'FREE_TRIAL'
            """, Integer.class, caseId);
        Integer nextNumber = jdbcTemplate.queryForObject("""
            SELECT COALESCE(max(ts.session_number), 0) + 1
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id = ts.appointment_id
            WHERE ts.case_episode_id = ? AND a.booking_type <> 'FREE_TRIAL'
            """, Integer.class, caseId);
        if ((count != null && count >= MAX_CASE_SESSIONS)
            || nextNumber == null || nextNumber > entitlement) {
            throw new ApiException(HttpStatus.CONFLICT, "CASE_SESSION_LIMIT_REACHED",
                "The case has reached its permitted session limit.");
        }
        return nextNumber;
    }
}
