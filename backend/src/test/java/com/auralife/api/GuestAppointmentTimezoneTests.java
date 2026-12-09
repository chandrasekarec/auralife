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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class GuestAppointmentTimezoneTests {
    @Autowired
    private ProgramRepository programRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${local.server.port}")
    private int port;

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
              "phoneE164": "+14155552671",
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

        Assertions.assertEquals(201, response.statusCode());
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
              "phoneE164": "+14155552671",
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
              "phoneE164": "+14155552671",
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
