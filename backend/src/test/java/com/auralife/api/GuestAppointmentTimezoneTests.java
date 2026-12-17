package com.auralife.api;

import com.auralife.api.entity.Program;
import com.auralife.api.entity.SessionType;
import com.auralife.api.repository.ProgramRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class GuestAppointmentTimezoneTests {
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ProgramRepository programRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${local.server.port}")
    private int port;

    @BeforeEach
    void createTestSchemas() {
        AuditTestSchema.create(jdbcTemplate);
        PricingTestSchema.create(jdbcTemplate);
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.healer_daily_availability (
                healer_id uuid NOT NULL,
                available_date date NOT NULL,
                daily_capacity smallint NOT NULL,
                time_slots json NOT NULL,
                active boolean NOT NULL
            )
            """);
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.notification_automation_executions (
                id uuid DEFAULT random_uuid() PRIMARY KEY,
                rule_id uuid,
                external_execution_id varchar(120) NOT NULL UNIQUE,
                trigger_event varchar(80) NOT NULL,
                customer_id uuid,
                case_episode_id uuid,
                appointment_id uuid,
                session_id uuid,
                entity_type varchar(80),
                entity_id uuid,
                started_at timestamp with time zone NOT NULL DEFAULT now(),
                completed_at timestamp with time zone,
                duration_ms bigint,
                status varchar(24) NOT NULL DEFAULT 'PENDING',
                result varchar(40),
                error_details text,
                eligibility_result varchar(40),
                consent_result varchar(40),
                notification_ids jsonb NOT NULL DEFAULT '[]'::jsonb,
                created_at timestamp with time zone NOT NULL DEFAULT now(),
                updated_at timestamp with time zone NOT NULL DEFAULT now()
            )
            """);
        jdbcTemplate.execute("ALTER TABLE auralife.notification_deliveries ADD COLUMN IF NOT EXISTS customer_id uuid");
        jdbcTemplate.execute("ALTER TABLE auralife.notification_deliveries ADD COLUMN IF NOT EXISTS session_id uuid");
        jdbcTemplate.execute("ALTER TABLE auralife.notification_deliveries ADD COLUMN IF NOT EXISTS category varchar(40)");
        jdbcTemplate.execute("ALTER TABLE auralife.notification_deliveries ADD COLUMN IF NOT EXISTS source varchar(40)");
        jdbcTemplate.execute("ALTER TABLE auralife.notification_deliveries ADD COLUMN IF NOT EXISTS template_code varchar(80)");
        jdbcTemplate.execute("ALTER TABLE auralife.notification_deliveries ADD COLUMN IF NOT EXISTS scheduled_at timestamp with time zone");
    }

    @Test
    void acceptsAndReturnsAppointmentTimeInIndiaTimezone() throws Exception {
        String programSlug = "test-program-" + UUID.randomUUID().toString().substring(0, 8);
        Program program = new Program(programSlug);
        program.setActive(true);
        program.setPublished(true);
        program.getSessionTypes().add(SessionType.ONLINE);
        program.setSessionDurationMinutes((short) 45);
        programRepository.saveAndFlush(program);

        String payload = """
            {
              "fullName": "Test Client",
              "phoneE164": "+12025550123",
              "programSlug": "%s",
              "requestedStartAt": "2026-12-18T16:00:00+05:30",
              "timezone": "Asia/Kolkata",
              "sessionType": "ONLINE",
              "privacyConsentAccepted": true,
              "wellnessDisclaimerAccepted": true
            }
            """.formatted(programSlug);

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/api/v1/appointments"))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(payload))
            .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        Assertions.assertEquals(201, response.statusCode(), "Response body: " + response.body());
        Assertions.assertTrue(response.body().contains("\"status\":\"PENDING\""));
        Assertions.assertTrue(response.body().contains("\"requestedStartAt\":\"2026-12-18T16:00:00+05:30\""));
    }

    @Test
    void serializesInstantAndOffsetDateTimeInIndiaTimezone() throws Exception {
        String json = objectMapper.writeValueAsString(Map.of(
            "instant", Instant.parse("2026-12-30T10:30:00Z"),
            "offsetDateTime", OffsetDateTime.parse("2026-12-30T10:30:00Z")
        ));

        Assertions.assertTrue(json.contains("\"instant\":\"2026-12-30T16:00:00+05:30\""));
        Assertions.assertTrue(json.contains("\"offsetDateTime\":\"2026-12-30T16:00:00+05:30\""));
    }

    @Test
    void rejectsBookingTimezoneOtherThanIndia() throws Exception {
        String payload = """
            {
              "fullName": "Test Client",
              "phoneE164": "+12025550123",
              "programSlug": "unused-program",
              "requestedStartAt": "2026-12-18T16:00:00+05:30",
              "timezone": "America/New_York",
              "sessionType": "ONLINE",
              "privacyConsentAccepted": true,
              "wellnessDisclaimerAccepted": true
            }
            """;
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/api/v1/appointments"))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(payload))
            .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        Assertions.assertEquals(400, response.statusCode());
        Assertions.assertTrue(response.body().contains("\"code\":\"UNSUPPORTED_TIMEZONE\""));
    }

    @Test
    void rejectsAppointmentTimestampWithoutIndiaOffset() throws Exception {
        String payload = """
            {
              "fullName": "Test Client",
              "phoneE164": "+12025550123",
              "programSlug": "unused-program",
              "requestedStartAt": "2026-12-18T10:30:00Z",
              "timezone": "Asia/Kolkata",
              "sessionType": "ONLINE",
              "privacyConsentAccepted": true,
              "wellnessDisclaimerAccepted": true
            }
            """;
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/api/v1/appointments"))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(payload))
            .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        Assertions.assertEquals(400, response.statusCode());
        Assertions.assertTrue(response.body().contains("\"code\":\"UNSUPPORTED_TIMEZONE\""));
    }
}
