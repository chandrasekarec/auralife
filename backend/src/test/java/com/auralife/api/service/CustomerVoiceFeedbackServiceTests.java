package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.auralife.api.dto.VoiceTranscriptionResponse;
import com.auralife.api.entity.Customer;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.CustomerRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class CustomerVoiceFeedbackServiceTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private CustomerRepository customers;
    @Mock private LocalWhisperTranscriptionService whisper;
    @Mock private AuditTrailService audit;

    @Test
    void consentIsRequiredBeforeAudioValidationOrPersistence() {
        UUID userId = UUID.randomUUID();
        Customer customer = customer(UUID.randomUUID());
        when(customers.findByUserId(userId)).thenReturn(Optional.of(customer));

        ApiException error = assertThrows(ApiException.class, () -> service(true, 0).submit(
            userId, UUID.randomUUID(), UUID.randomUUID(), "EN", false, 12, "upload-key", null));

        assertEquals("VOICE_CONSENT_REQUIRED", error.getCode());
        verify(whisper, never()).validateRecording(anyString(), any(byte[].class));
        verify(jdbc, never()).update(anyString(), ArgumentMatchers.<Object[]>any());
    }

    @Test
    void durationOutsideConfiguredRecordingBoundsIsRejected() {
        UUID userId = UUID.randomUUID();
        Customer customer = customer(UUID.randomUUID());
        when(customers.findByUserId(userId)).thenReturn(Optional.of(customer));

        ApiException error = assertThrows(ApiException.class, () -> service(true, 0).submit(
            userId, UUID.randomUUID(), UUID.randomUUID(), "TA", true, 601, "upload-key",
            audio()));

        assertEquals("VOICE_DURATION_INVALID", error.getCode());
        verify(jdbc, never()).update(anyString(), ArgumentMatchers.<Object[]>any());
    }

    @Test
    void submitPersistsSessionLinksLanguageDurationAndCreationAudit() {
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID caseId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID appointmentId = UUID.randomUUID();
        UUID healerId = UUID.randomUUID();
        String idempotencyKey = "upload-key";
        Customer customer = customer(customerId);
        when(customers.findByUserId(userId)).thenReturn(Optional.of(customer));
        when(whisper.isEnabled()).thenReturn(true);
        when(jdbc.query(contains("idempotency_key=? AND customer_id=?"),
            ArgumentMatchers.<ResultSetExtractor<Map<String, Object>>>any(),
            eq(idempotencyKey), eq(customerId))).thenReturn(null);
        when(jdbc.queryForObject(contains("SELECT EXISTS"), eq(Boolean.class), eq(idempotencyKey)))
            .thenReturn(false);
        Map<String, Object> session = new HashMap<>();
        session.put("appointmentId", appointmentId);
        session.put("healerId", healerId);
        session.put("sessionStatus", "COMPLETED");
        session.put("sessionNumber", 3);
        when(jdbc.query(contains("SELECT a.id AS appointment_id"),
            ArgumentMatchers.<ResultSetExtractor<Map<String, Object>>>any(),
            eq(sessionId), eq(customerId), eq(caseId))).thenReturn(session);
        when(jdbc.update(contains("INSERT INTO auralife.voice_feedback"),
            any(), any(), any(), any(), any(), any(), any(), any(), any(),
            any(), any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(1);

        Map<String, Object> result = service(true, 0).submit(userId, caseId, sessionId,
            "TA", true, 42, idempotencyKey, audio());

        UUID feedbackId = (UUID) result.get("id");
        assertEquals("PENDING", result.get("transcriptionStatus"));
        ArgumentCaptor<Object> insertArgs = ArgumentCaptor.forClass(Object.class);
        verify(jdbc).update(contains("INSERT INTO auralife.voice_feedback"),
            insertArgs.capture(), insertArgs.capture(), insertArgs.capture(), insertArgs.capture(),
            insertArgs.capture(), insertArgs.capture(), insertArgs.capture(), insertArgs.capture(),
            insertArgs.capture(), insertArgs.capture(), insertArgs.capture(), insertArgs.capture(),
            insertArgs.capture(), insertArgs.capture(), insertArgs.capture(), insertArgs.capture(),
            insertArgs.capture(), insertArgs.capture());
        List<Object> values = insertArgs.getAllValues();
        assertEquals(3, values.get(3));
        assertEquals(customerId, values.get(5));
        assertEquals(appointmentId, values.get(6));
        assertEquals(healerId, values.get(7));
        assertEquals(userId, values.get(8));
        assertEquals("CUSTOMER", values.get(9));
        assertEquals(42, values.get(10));
        assertEquals("audio/webm", values.get(12));
        assertEquals(idempotencyKey, values.get(17));
        verify(audit).record(eq(userId), eq("VOICE_FEEDBACK_CREATED"), eq("VOICE_FEEDBACK"),
            eq(feedbackId), isNull(), ArgumentMatchers.argThat(metadata ->
                "TA".equals(metadata.get("language"))
                    && Integer.valueOf(42).equals(metadata.get("recordingDurationSeconds"))
                    && sessionId.equals(metadata.get("therapySessionId"))),
            isNull(), eq("SUCCESS"), eq(idempotencyKey), isNull(), isNull());
    }

    @Test
    void disabledProviderRetainsFeedbackAndReportsRetryAsUnavailable() {
        UUID userId = UUID.randomUUID();

        ApiException error = assertThrows(ApiException.class, () ->
            service(false, 0).retry(userId, UUID.randomUUID()));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatus());
        assertEquals("VOICE_TRANSCRIPTION_UNAVAILABLE", error.getCode());
        verify(customers, never()).findByUserId(userId);
        verify(jdbc, never()).update(anyString(), ArgumentMatchers.<Object[]>any());
    }

    @Test
    void transcriptionUsesTheSelectedOriginalLanguageWithoutTranslation() {
        UUID id = UUID.randomUUID();
        UUID claimToken = UUID.randomUUID();
        Map<String, Object> claimed = new HashMap<>();
        claimed.put("id", id);
        claimed.put("data", new byte[]{1, 2, 3});
        claimed.put("type", "audio/webm");
        claimed.put("language", "TA");
        claimed.put("attempts", 0);
        claimed.put("claimToken", claimToken);
        when(whisper.isEnabled()).thenReturn(true);
        when(jdbc.query(contains("RETURNING id,audio_data"),
            ArgumentMatchers.<ResultSetExtractor<Map<String, Object>>>any())).thenReturn(claimed);
        when(whisper.transcribe(any(MultipartFile.class), eq("ta")))
            .thenReturn(new VoiceTranscriptionResponse("தமிழ் உரை", "WHISPER_CPP"));
        lenient().when(jdbc.update(contains("SET transcript_original=?"), any(), any(), any(), any()))
            .thenReturn(1);

        service(true, 0).processOnePending();

        verify(whisper).transcribe(any(MultipartFile.class), eq("ta"));
        ArgumentCaptor<Object> updateArgs = ArgumentCaptor.forClass(Object.class);
        verify(jdbc).update(contains("SET transcript_original=?"),
            updateArgs.capture(), updateArgs.capture(), updateArgs.capture(), updateArgs.capture());
        assertEquals("தமிழ் உரை", updateArgs.getAllValues().get(0));
        assertEquals(claimToken, updateArgs.getAllValues().get(3));
        verify(audit).record(isNull(), eq("VOICE_FEEDBACK_TRANSCRIPTION_SUCCEEDED"),
            eq("VOICE_FEEDBACK"), eq(id), ArgumentMatchers.<Map<String, ?>>any(),
            ArgumentMatchers.<Map<String, ?>>any(),
            isNull(), eq("SUCCESS"), isNull(), isNull(), isNull());
    }

    @Test
    void transcriptionFailureIsLoggedAndQueuedForBoundedRetry() {
        UUID id = UUID.randomUUID();
        UUID claimToken = UUID.randomUUID();
        Map<String, Object> claimed = new HashMap<>();
        claimed.put("id", id);
        claimed.put("data", new byte[]{1, 2, 3});
        claimed.put("type", "audio/webm");
        claimed.put("language", "EN");
        claimed.put("attempts", 0);
        claimed.put("claimToken", claimToken);
        when(whisper.isEnabled()).thenReturn(true);
        when(jdbc.query(contains("RETURNING id,audio_data"),
            ArgumentMatchers.<ResultSetExtractor<Map<String, Object>>>any())).thenReturn(claimed);
        when(whisper.transcribe(any(MultipartFile.class), eq("en")))
            .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "WHISPER_UNAVAILABLE", "Not available."));
        lenient().when(jdbc.update(contains("SET transcription_attempts=?"),
            any(), any(), any(), any(), any(), any(), any())).thenReturn(1);

        service(true, 0).processOnePending();

        ArgumentCaptor<Object> updateArgs = ArgumentCaptor.forClass(Object.class);
        verify(jdbc).update(contains("SET transcription_attempts=?"),
            updateArgs.capture(), updateArgs.capture(), updateArgs.capture(), updateArgs.capture(),
            updateArgs.capture(), updateArgs.capture(), updateArgs.capture());
        assertEquals(1, updateArgs.getAllValues().get(0));
        assertEquals("PENDING", updateArgs.getAllValues().get(1));
        verify(audit).record(isNull(), eq("VOICE_FEEDBACK_TRANSCRIPTION_FAILED"),
            eq("VOICE_FEEDBACK"), eq(id), ArgumentMatchers.<Map<String, ?>>any(),
            ArgumentMatchers.<Map<String, ?>>any(),
            isNull(), eq("FAILURE"), isNull(), isNull(), isNull());
    }

    private CustomerVoiceFeedbackService service(boolean providerEnabled, int retentionDays) {
        whenOrDoNothingProvider(providerEnabled);
        return new CustomerVoiceFeedbackService(jdbc, customers, whisper, audit, true, retentionDays);
    }

    private void whenOrDoNothingProvider(boolean enabled) {
        lenient().when(whisper.isEnabled()).thenReturn(enabled);
    }

    private static Customer customer(UUID id) {
        Customer customer = mock(Customer.class);
        when(customer.getId()).thenReturn(id);
        return customer;
    }

    private static MockMultipartFile audio() {
        return new MockMultipartFile("audio", "feedback.webm", "audio/webm", new byte[]{1, 2, 3});
    }
}
