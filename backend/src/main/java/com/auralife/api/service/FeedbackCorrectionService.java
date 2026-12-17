package com.auralife.api.service;

import com.auralife.api.dto.FeedbackCorrectionRequest;
import com.auralife.api.dto.FeedbackCorrectionRestoreRequest;
import com.auralife.api.exception.ApiException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class FeedbackCorrectionService {
    private final JdbcTemplate jdbc;
    private final AuditTrailService audit;

    public FeedbackCorrectionService(JdbcTemplate jdbc, AuditTrailService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> adminList() {
        return jdbc.queryForList("""
            SELECT vf.id, 'VOICE' AS feedback_type, vf.customer_id, c.full_name AS customer_name,
                   vf.case_episode_id, ce.case_ref, a.booking_reference, vf.therapy_session_id,
                   vf.checkpoint_session, h.display_name AS healer_name, vf.language,
                   vf.transcription_status, vf.feedback_status, vf.submitted_at,
                   vf.audio_data IS NOT NULL AS audio_available,
                   vf.transcript_original AS content_original,
                   vf.transcript_corrected AS content_corrected, vf.correction_version,
                   COALESCE(last_change.corrected_at, vf.updated_at, vf.submitted_at) AS last_modified_at,
                   last_change.corrected_by_user_id AS last_modified_by_user_id,
                   last_change.corrected_by AS last_modified_by
            FROM auralife.voice_feedback vf
            JOIN auralife.customers c ON c.id = vf.customer_id
            JOIN auralife.case_episodes ce ON ce.id = vf.case_episode_id
            LEFT JOIN auralife.appointments a ON a.id = vf.appointment_id
            LEFT JOIN auralife.healers h ON h.id = vf.healer_id
            LEFT JOIN LATERAL (
                SELECT history.corrected_at, history.corrected_by AS corrected_by_user_id,
                       u.email AS corrected_by
                FROM auralife.feedback_correction_history history
                JOIN auralife.users u ON u.id = history.corrected_by
                WHERE history.voice_feedback_id = vf.id
                ORDER BY history.version DESC
                LIMIT 1
            ) last_change ON true
            WHERE vf.submitted_by_role = 'CUSTOMER' AND vf.deleted_at IS NULL

            UNION ALL

            SELECT cpf.id, 'TEXT' AS feedback_type, cpf.customer_id, c.full_name AS customer_name,
                   cpf.case_episode_id, ce.case_ref, a.booking_reference, cpf.therapy_session_id,
                   ts.session_number AS checkpoint_session, h.display_name AS healer_name,
                   cpf.language, 'NOT_APPLICABLE' AS transcription_status, 'SUBMITTED' AS feedback_status,
                   cpf.submitted_at, false AS audio_available,
                   cpf.message AS content_original, cpf.corrected_message AS content_corrected,
                   cpf.correction_version,
                   COALESCE(last_change.corrected_at, cpf.updated_at, cpf.submitted_at) AS last_modified_at,
                   last_change.corrected_by_user_id AS last_modified_by_user_id,
                   last_change.corrected_by AS last_modified_by
            FROM auralife.customer_portal_feedback cpf
            JOIN auralife.customers c ON c.id = cpf.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id = cpf.case_episode_id
            LEFT JOIN auralife.therapy_sessions ts ON ts.id = cpf.therapy_session_id
            LEFT JOIN auralife.appointments a ON a.id = ts.appointment_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            LEFT JOIN LATERAL (
                SELECT history.corrected_at, history.corrected_by AS corrected_by_user_id,
                       u.email AS corrected_by
                FROM auralife.feedback_correction_history history
                JOIN auralife.users u ON u.id = history.corrected_by
                WHERE history.customer_portal_feedback_id = cpf.id
                ORDER BY history.version DESC
                LIMIT 1
            ) last_change ON true
            ORDER BY submitted_at DESC
            """);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> healerList(UUID userId) {
        return jdbc.queryForList("""
            SELECT vf.id, 'VOICE' AS feedback_type, c.full_name AS customer_name,
                   ce.case_ref, a.booking_reference, vf.therapy_session_id, vf.checkpoint_session,
                   vf.language, vf.transcription_status, vf.feedback_status, vf.submitted_at,
                   vf.audio_data IS NOT NULL AS audio_available,
                   vf.transcript_original AS content_original,
                   vf.transcript_corrected AS content_corrected
            FROM auralife.voice_feedback vf
            JOIN auralife.customers c ON c.id = vf.customer_id
            JOIN auralife.case_episodes ce ON ce.id = vf.case_episode_id
            LEFT JOIN auralife.appointments a ON a.id = vf.appointment_id
            WHERE vf.submitted_by_role = 'CUSTOMER' AND vf.deleted_at IS NULL AND EXISTS (
                SELECT 1
                FROM auralife.healers healer
                JOIN auralife.case_assignment_history assignment
                  ON assignment.healer_id = healer.id
                WHERE healer.user_id = ?
                  AND assignment.case_episode_id = vf.case_episode_id
                  AND assignment.unassigned_at IS NULL
            )

            UNION ALL

            SELECT cpf.id, 'TEXT' AS feedback_type, c.full_name AS customer_name,
                   ce.case_ref, a.booking_reference, cpf.therapy_session_id,
                   ts.session_number AS checkpoint_session, cpf.language,
                   'NOT_APPLICABLE' AS transcription_status, 'SUBMITTED' AS feedback_status,
                   cpf.submitted_at, false AS audio_available,
                   cpf.message AS content_original,
                   cpf.corrected_message AS content_corrected
            FROM auralife.customer_portal_feedback cpf
            JOIN auralife.customers c ON c.id = cpf.customer_id
            JOIN auralife.case_episodes ce ON ce.id = cpf.case_episode_id
            LEFT JOIN auralife.therapy_sessions ts ON ts.id = cpf.therapy_session_id
            LEFT JOIN auralife.appointments a ON a.id = ts.appointment_id
            WHERE EXISTS (
                SELECT 1
                FROM auralife.healers healer
                JOIN auralife.case_assignment_history assignment
                  ON assignment.healer_id = healer.id
                WHERE healer.user_id = ?
                  AND assignment.case_episode_id = cpf.case_episode_id
                  AND assignment.unassigned_at IS NULL
            )
            ORDER BY submitted_at DESC
            """, userId, userId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> history(String rawType, UUID feedbackId) {
        FeedbackType type = feedbackType(rawType);
        String idColumn = type == FeedbackType.VOICE ? "voice_feedback_id" : "customer_portal_feedback_id";
        String scope = type == FeedbackType.VOICE
            ? " AND EXISTS (SELECT 1 FROM auralife.voice_feedback vf "
                + "WHERE vf.id = history.voice_feedback_id AND vf.submitted_by_role = 'CUSTOMER')"
            : "";
        return jdbc.queryForList("""
            SELECT id, feedback_type,
                   COALESCE(voice_feedback_id, customer_portal_feedback_id) AS feedback_id,
                   original_content, previous_corrected_content, new_corrected_content,
                   reason, corrected_by AS corrected_by_user_id, u.email AS corrected_by,
                   corrected_at, version
            FROM auralife.feedback_correction_history history
            JOIN auralife.users u ON u.id = history.corrected_by
            WHERE feedback_type = ? AND %s = ?%s
            ORDER BY version ASC
            """.formatted(idColumn, scope), type.name(), feedbackId);
    }

    @Transactional
    public Map<String, Object> correct(UUID feedbackId, UUID actorId, FeedbackCorrectionRequest request) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CORRECTION_REQUEST_REQUIRED",
                "Correction details are required.");
        }
        FeedbackType type = feedbackType(request.feedbackType());
        String correction = requireText(request.correction(), "CORRECTION_REQUIRED", "Corrected feedback is required.");
        if (type == FeedbackType.TEXT && correction.length() > 4000) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CORRECTION_TOO_LONG",
                "Corrected text feedback must be 4000 characters or fewer.");
        }
        String reason = requireReason(request.reason());
        int expectedVersion = requireVersion(request.expectedVersion());
        Map<String, Object> row = lockFeedback(type, feedbackId);
        int currentVersion = ((Number) row.get("correction_version")).intValue();
        verifyVersion(expectedVersion, currentVersion);
        String original = (String) row.get("original_content");
        if (!StringUtils.hasText(original)) {
            throw new ApiException(HttpStatus.CONFLICT, "FEEDBACK_CONTENT_UNAVAILABLE",
                "Feedback content is not available for correction yet.");
        }
        return saveCorrection(type, feedbackId, actorId, row, correction, reason, currentVersion);
    }

    @Transactional
    public Map<String, Object> restore(
        UUID feedbackId,
        UUID actorId,
        FeedbackCorrectionRestoreRequest request
    ) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "RESTORE_REQUEST_REQUIRED",
                "Restore details are required.");
        }
        FeedbackType type = feedbackType(request.feedbackType());
        int restoreVersion = requireVersion(request.version());
        if (restoreVersion == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "RESTORE_VERSION_INVALID",
                "Choose a corrected version to restore.");
        }
        String reason = requireReason(request.reason());
        int expectedVersion = requireVersion(request.expectedVersion());
        Map<String, Object> row = lockFeedback(type, feedbackId);
        int currentVersion = ((Number) row.get("correction_version")).intValue();
        verifyVersion(expectedVersion, currentVersion);
        String target = previousContent(type, feedbackId, restoreVersion);
        if (!StringUtils.hasText(target)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "FEEDBACK_VERSION_NOT_FOUND",
                "The selected correction version was not found.");
        }
        if (!StringUtils.hasText((String) row.get("original_content"))) {
            throw new ApiException(HttpStatus.CONFLICT, "FEEDBACK_CONTENT_UNAVAILABLE",
                "Feedback content is not available for correction yet.");
        }
        return saveCorrection(type, feedbackId, actorId, row, target, reason, currentVersion);
    }

    private Map<String, Object> lockFeedback(FeedbackType type, UUID feedbackId) {
        String sql = type == FeedbackType.VOICE
            ? """
              SELECT transcript_original AS original_content, transcript_corrected AS corrected_content,
                     correction_version
              FROM auralife.voice_feedback
              WHERE id = ? AND submitted_by_role = 'CUSTOMER' FOR UPDATE
              """
            : """
              SELECT message AS original_content, corrected_message AS corrected_content, correction_version
              FROM auralife.customer_portal_feedback WHERE id = ? FOR UPDATE
              """;
        try {
            return jdbc.queryForMap(sql, feedbackId);
        } catch (EmptyResultDataAccessException missing) {
            throw new ApiException(HttpStatus.NOT_FOUND, "FEEDBACK_NOT_FOUND", "Feedback record not found.");
        }
    }

    private String previousContent(FeedbackType type, UUID feedbackId, int version) {
        String idColumn = type == FeedbackType.VOICE ? "voice_feedback_id" : "customer_portal_feedback_id";
        try {
            return jdbc.queryForObject("""
                SELECT new_corrected_content FROM auralife.feedback_correction_history
                WHERE feedback_type = ? AND %s = ? AND version = ?
                """.formatted(idColumn), String.class, type.name(), feedbackId, version);
        } catch (EmptyResultDataAccessException missing) {
            return null;
        }
    }

    private Map<String, Object> saveCorrection(
        FeedbackType type,
        UUID feedbackId,
        UUID actorId,
        Map<String, Object> row,
        String correction,
        String reason,
        int currentVersion
    ) {
        String original = (String) row.get("original_content");
        String previous = (String) row.get("corrected_content");
        String updateSql = type == FeedbackType.VOICE
            ? """
              UPDATE auralife.voice_feedback
              SET transcript_corrected = ?, correction_version = ?, updated_at = now()
              WHERE id = ?
              """
            : """
              UPDATE auralife.customer_portal_feedback
              SET corrected_message = ?, correction_version = ?, updated_at = now()
              WHERE id = ?
              """;
        int newVersion = currentVersion + 1;
        jdbc.update(updateSql, correction, newVersion, feedbackId);
        jdbc.update("""
            INSERT INTO auralife.feedback_correction_history
              (feedback_type, voice_feedback_id, customer_portal_feedback_id, original_content,
               previous_corrected_content, new_corrected_content, reason, corrected_by, version)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            type.name(),
            type == FeedbackType.VOICE ? feedbackId : null,
            type == FeedbackType.TEXT ? feedbackId : null,
            original, previous, correction, reason, actorId, newVersion);
        audit.record(actorId,
            type == FeedbackType.VOICE ? "VOICE_FEEDBACK_TRANSCRIPTION_EDITED" : "CUSTOMER_FEEDBACK_CORRECTED",
            type == FeedbackType.VOICE ? "VOICE_FEEDBACK" : "CUSTOMER_PORTAL_FEEDBACK",
            feedbackId, Map.of("correctionVersion", currentVersion),
            Map.of("correctionVersion", newVersion), reason, "SUCCESS", null, null, null);
        return Map.of("feedbackId", feedbackId, "feedbackType", type.name(), "version", newVersion);
    }

    private static FeedbackType feedbackType(String value) {
        if (!StringUtils.hasText(value)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FEEDBACK_TYPE_REQUIRED",
                "Feedback type must be VOICE or TEXT.");
        }
        try {
            return FeedbackType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FEEDBACK_TYPE_INVALID",
                "Feedback type must be VOICE or TEXT.");
        }
    }

    private static String requireText(String value, String code, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, code, message);
        }
        return value;
    }

    private static String requireReason(String value) {
        String reason = requireText(value, "CORRECTION_REASON_REQUIRED", "A correction reason is required.").trim();
        if (reason.length() > 1000) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CORRECTION_REASON_TOO_LONG",
                "Correction reason must be 1000 characters or fewer.");
        }
        return reason;
    }

    private static int requireVersion(Integer version) {
        if (version == null || version < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CORRECTION_VERSION_REQUIRED",
                "A valid correction version is required.");
        }
        return version;
    }

    private static void verifyVersion(int expected, int actual) {
        if (expected != actual) {
            throw new ApiException(HttpStatus.CONFLICT, "FEEDBACK_VERSION_CONFLICT",
                "Feedback changed since it was opened. Reload it before saving.");
        }
    }

    private enum FeedbackType {
        VOICE,
        TEXT
    }
}
