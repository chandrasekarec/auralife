package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.auralife.api.controller.AdminVoiceFeedbackController;
import com.auralife.api.dto.FeedbackCorrectionRequest;
import com.auralife.api.dto.FeedbackCorrectionRestoreRequest;
import com.auralife.api.exception.ApiException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;

@ExtendWith(MockitoExtension.class)
class FeedbackCorrectionServiceTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private AuditTrailService audit;

    @Test
    void correctionStoresSeparateVersionAndDoesNotUpdateOriginal() {
        UUID feedbackId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        when(jdbc.queryForMap(contains("FOR UPDATE"), eq(feedbackId)))
            .thenReturn(feedbackRow("I felt gud", null, 0));
        FeedbackCorrectionService service = new FeedbackCorrectionService(jdbc, audit);

        Map<String, Object> result = service.correct(feedbackId, adminId,
            new FeedbackCorrectionRequest("VOICE", "I felt good.", "Fixed transcription", 0));

        assertEquals(1, result.get("version"));
        verify(jdbc).update(contains("SET transcript_corrected = ?"), eq("I felt good."), eq(1), eq(feedbackId));
        verify(jdbc).update(contains("INSERT INTO auralife.feedback_correction_history"),
            eq("VOICE"), eq(feedbackId), isNull(), eq("I felt gud"), isNull(),
            eq("I felt good."), eq("Fixed transcription"), eq(adminId), eq(1));
    }

    @Test
    void staleCorrectionVersionIsRejectedWithoutWriting() {
        UUID feedbackId = UUID.randomUUID();
        when(jdbc.queryForMap(contains("FOR UPDATE"), eq(feedbackId)))
            .thenReturn(feedbackRow("Original", "Existing correction", 2));
        FeedbackCorrectionService service = new FeedbackCorrectionService(jdbc, audit);

        ApiException error = assertThrows(ApiException.class, () -> service.correct(
            feedbackId, UUID.randomUUID(),
            new FeedbackCorrectionRequest("TEXT", "New correction", "Reason", 1)));

        assertEquals("FEEDBACK_VERSION_CONFLICT", error.getCode());
        verify(jdbc, never()).update(org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.<Object[]>any());
    }

    @Test
    void correctionReasonIsMandatoryBeforeReadingOrWritingFeedback() {
        FeedbackCorrectionService service = new FeedbackCorrectionService(jdbc, audit);

        ApiException error = assertThrows(ApiException.class, () -> service.correct(
            UUID.randomUUID(), UUID.randomUUID(),
            new FeedbackCorrectionRequest("TEXT", "Edited feedback", "  ", 0)));

        assertEquals("CORRECTION_REASON_REQUIRED", error.getCode());
        verify(jdbc, never()).queryForMap(org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.<Object[]>any());
    }

    @Test
    void correctionPreservesTamilText() {
        UUID feedbackId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        String tamilText = "இந்த அமர்வு மிகவும் நல்லது.";
        when(jdbc.queryForMap(contains("FOR UPDATE"), eq(feedbackId)))
            .thenReturn(feedbackRow("இந்த அமர்வு நல்லது", null, 0));
        FeedbackCorrectionService service = new FeedbackCorrectionService(jdbc, audit);

        service.correct(feedbackId, adminId,
            new FeedbackCorrectionRequest("TEXT", tamilText, "Added punctuation", 0));

        verify(jdbc).update(contains("SET corrected_message = ?"), eq(tamilText), eq(1), eq(feedbackId));
    }

    @Test
    void healerFeedbackQueryIsRestrictedToCurrentlyAssignedCases() {
        UUID healerUserId = UUID.randomUUID();
        when(jdbc.queryForList(contains("assignment.unassigned_at IS NULL"), eq(healerUserId), eq(healerUserId)))
            .thenReturn(List.of());
        FeedbackCorrectionService service = new FeedbackCorrectionService(jdbc, audit);

        assertEquals(List.of(), service.healerList(healerUserId));

        verify(jdbc).queryForList(contains("assignment.unassigned_at IS NULL"),
            eq(healerUserId), eq(healerUserId));
    }

    @Test
    void restoreCreatesANewVersionInsteadOfDeletingHistory() {
        UUID feedbackId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        when(jdbc.queryForMap(contains("FOR UPDATE"), eq(feedbackId)))
            .thenReturn(feedbackRow("Original", "Newest correction", 2));
        when(jdbc.queryForObject(contains("new_corrected_content"), eq(String.class),
            eq("TEXT"), eq(feedbackId), eq(1))).thenReturn("Earlier correction");
        FeedbackCorrectionService service = new FeedbackCorrectionService(jdbc, audit);

        Map<String, Object> result = service.restore(feedbackId, adminId,
            new FeedbackCorrectionRestoreRequest("TEXT", 1, "Restore reviewed version", 2));

        assertEquals(3, result.get("version"));
        verify(jdbc).update(contains("SET corrected_message = ?"), eq("Earlier correction"), eq(3), eq(feedbackId));
        verify(jdbc).update(contains("INSERT INTO auralife.feedback_correction_history"),
            eq("TEXT"), isNull(), eq(feedbackId), eq("Original"),
            eq("Newest correction"), eq("Earlier correction"), eq("Restore reviewed version"), eq(adminId), eq(3));
    }

    @Test
    void feedbackManagementEndpointsAreRestrictedToAdmins() {
        PreAuthorize authorization = AdminVoiceFeedbackController.class.getAnnotation(PreAuthorize.class);

        assertNotNull(authorization);
        assertEquals("hasRole('ADMIN')", authorization.value());
    }

    private static Map<String, Object> feedbackRow(String original, String corrected, int version) {
        Map<String, Object> row = new HashMap<>();
        row.put("original_content", original);
        row.put("corrected_content", corrected);
        row.put("correction_version", version);
        return row;
    }
}
