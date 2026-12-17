package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.auralife.api.exception.ApiException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class HealerPayoutServicePostgresTests {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
        new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private HealerPayoutService payouts;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("app.security.jwt-secret-base64",
            () -> "dGVzdC1vbmx5LWtleS1tYXRlcmlhbC1mb3ItdGVzdHMtMzItYnl0ZXMh");
    }

    @Test
    @Transactional
    void generationOnlyIncludesCompletedSessionsAndIsIdempotentForSamePeriod() {
        UUID actorId = user("payout-admin");
        UUID healerId = healer("payout-healer");
        UUID programId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        OffsetDateTime start = today.atTime(10, 0).atZone(ZoneId.of("Asia/Kolkata")).toOffsetDateTime();
        jdbc.update("INSERT INTO auralife.programs(id,slug,active,published) VALUES (?, ?, true, true)",
            programId, "payout-test-" + programId);
        jdbc.update("""
            INSERT INTO auralife.customers(id,full_name,phone_e164)
            VALUES (?, 'Payout Test Customer', '+919999991001')
            """, customerId);

        UUID completedAppointment = appointment(healerId, customerId, programId, start, "DISTANCE");
        UUID pendingAppointment = appointment(healerId, customerId, programId, start.plusDays(1), "DISTANCE");
        jdbc.update("""
            INSERT INTO auralife.therapy_sessions(id,appointment_id,status,actual_start_at,actual_end_at)
            VALUES (?, ?, 'COMPLETED', ?, ?), (?, ?, 'SCHEDULED', NULL, NULL)
            """, UUID.randomUUID(), completedAppointment, start, start.plusMinutes(60),
            UUID.randomUUID(), pendingAppointment);
        jdbc.update("""
            INSERT INTO auralife.healer_compensation_rates(
                healer_id,compensation_model,session_type,rate_amount,effective_from,created_by
            ) VALUES (?,'DISTANCE','DISTANCE',300.00,?,?)
            """, healerId, today.minusDays(1), actorId);

        Map<String, Object> first = payouts.generate(healerId, today, today.plusDays(1), actorId);
        Map<String, Object> repeated = payouts.generate(healerId, today, today.plusDays(1), actorId);

        assertEquals(first.get("id"), repeated.get("id"));
        assertEquals(new BigDecimal("300.00"), first.get("grossAmount"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> lines = (List<Map<String, Object>>) first.get("lines");
        assertEquals(1, lines.size());
        assertEquals(1, jdbc.queryForObject(
            "SELECT count(*) FROM auralife.healer_payout_lines WHERE payout_id=?",
            Integer.class, first.get("id")));

        payouts.transition((UUID) first.get("id"), "PENDING_APPROVAL", null, null, actorId);
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            UPDATE auralife.healer_payout_lines SET rate_amount=0 WHERE payout_id=?
            """, first.get("id")));
    }

    @Test
    @Transactional
    void generationRejectsPeriodsWithoutCompletedEligibleSessions() {
        UUID actorId = user("payout-admin-no-session");
        UUID healerId = healer("payout-healer-no-session");
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        ApiException error = assertThrows(ApiException.class,
            () -> payouts.generate(healerId, today, today, actorId));
        assertEquals("NO_ELIGIBLE_SESSIONS", error.getCode());
    }

    private UUID user(String prefix) {
        UUID id = UUID.randomUUID();
        String email = prefix + "-" + id + "@example.test";
        jdbc.update("""
            INSERT INTO auralife.users(id,email,email_normalized,password_hash,status)
            VALUES (?, ?, ?, 'integration-test-hash', 'ACTIVE')
            """, id, email, email);
        return id;
    }

    private UUID healer(String prefix) {
        UUID userId = user(prefix);
        UUID id = UUID.randomUUID();
        String code = "ALH-" + id.toString().replace("-", "").substring(0, 12).toUpperCase();
        jdbc.update("""
            INSERT INTO auralife.healers(id,user_id,display_name,healer_code,full_name,active)
            VALUES (?, ?, 'Payout Test Healer', ?, 'Payout Test Healer', true)
            """, id, userId, code);
        return id;
    }

    private UUID appointment(UUID healerId, UUID customerId, UUID programId,
        OffsetDateTime start, String sessionType) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO auralife.appointments(
                id,customer_id,program_id,healer_id,requested_start_at,scheduled_start_at,
                scheduled_end_at,timezone,session_type,status,request_source
            ) VALUES (?, ?, ?, ?, ?, ?, ?, 'Asia/Kolkata', ?, 'CONFIRMED', 'ADMIN')
            """, id, customerId, programId, healerId, start, start, start.plusMinutes(60), sessionType);
        return id;
    }
}
