package com.auralife.api.service;

import com.auralife.api.dto.VoiceTranscriptionResponse;
import com.auralife.api.entity.Customer;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.CustomerRepository;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
public class CustomerVoiceFeedbackService {
    private static final Logger LOGGER = LoggerFactory.getLogger(CustomerVoiceFeedbackService.class);
    private static final long MAX_BYTES = 8L * 1024 * 1024;
    private static final int MAX_DURATION_SECONDS = 600;
    private static final int MAX_TRANSCRIPTION_ATTEMPTS = 3;
    private final JdbcTemplate jdbc;
    private final CustomerRepository customers;
    private final LocalWhisperTranscriptionService whisper;
    private final AuditTrailService audit;
    private final boolean workerEnabled;
    private final int audioRetentionDays;

    public CustomerVoiceFeedbackService(
        JdbcTemplate jdbc,
        CustomerRepository customers,
        LocalWhisperTranscriptionService whisper,
        AuditTrailService audit,
        @Value("${app.feedback.transcription-worker-enabled:true}") boolean workerEnabled,
        @Value("${app.feedback.audio-retention-days:0}") int audioRetentionDays
    ) {
        this.jdbc = jdbc;
        this.customers = customers;
        this.whisper = whisper;
        this.audit = audit;
        this.workerEnabled = workerEnabled;
        if (audioRetentionDays < 0) {
            throw new IllegalArgumentException("Voice feedback audio retention days cannot be negative.");
        }
        this.audioRetentionDays = audioRetentionDays;
    }

    @Transactional
    public Map<String,Object> submit(UUID userId, UUID caseId, UUID sessionId, String language,
            boolean consentAccepted, String key, MultipartFile audio) {
        return submit(userId, caseId, sessionId, language, consentAccepted, 1, key, audio);
    }

    @Transactional
    public Map<String, Object> submit(
        UUID userId,
        UUID caseId,
        UUID sessionId,
        String language,
        boolean consentAccepted,
        int durationSeconds,
        String key,
        MultipartFile audio
    ) {
        Customer customer = customers.findByUserId(userId).orElseThrow(() ->
            new ApiException(HttpStatus.FORBIDDEN,"CUSTOMER_PROFILE_REQUIRED","A customer account is required to submit feedback."));
        return submitFor(userId, "CUSTOMER", customer.getId(), caseId, sessionId,
            language, consentAccepted, durationSeconds, key, audio);
    }

    private Map<String, Object> submitFor(
        UUID userId,
        String role,
        UUID customerId,
        UUID caseId,
        UUID sessionId,
        String language,
        boolean consentAccepted,
        int durationSeconds,
        String key,
        MultipartFile audio
    ) {
        if (!consentAccepted) throw new ApiException(HttpStatus.BAD_REQUEST,"VOICE_CONSENT_REQUIRED","Consent is required before recording feedback.");
        String lang = language == null ? "" : language.trim().toUpperCase(Locale.ROOT);
        if (!List.of("EN","TA","HI").contains(lang)) throw new ApiException(HttpStatus.BAD_REQUEST,"VOICE_LANGUAGE_INVALID","Choose English, Tamil or Hindi.");
        if (durationSeconds < 1 || durationSeconds > MAX_DURATION_SECONDS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VOICE_DURATION_INVALID",
                "Recording duration must be between 1 second and 10 minutes.");
        }
        if (audio == null || audio.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST,"VOICE_AUDIO_REQUIRED","Record feedback before submitting.");
        if (audio.getSize() > MAX_BYTES) throw new ApiException(HttpStatus.CONTENT_TOO_LARGE,"VOICE_AUDIO_TOO_LARGE","The recording must be 8 MB or smaller.");
        String type = audio.getContentType() == null ? ""
            : audio.getContentType().split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        byte[] bytes;
        try {
            bytes = audio.getBytes();
        } catch (IOException ignored) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VOICE_AUDIO_UNREADABLE",
                "The recording could not be read.");
        }
        whisper.validateRecording(type,bytes);
        if (!StringUtils.hasText(key) || key.length()>80) throw new ApiException(HttpStatus.BAD_REQUEST,"IDEMPOTENCY_KEY_REQUIRED","A valid upload request key is required.");
        Map<String,Object> old = jdbc.query("SELECT id,transcription_status,submitted_at FROM auralife.voice_feedback WHERE idempotency_key=? AND customer_id=? AND submitted_by_role='CUSTOMER'",
            rs -> rs.next()?voiceFeedbackIdentity(rs):null,key,customerId);
        if (old != null) return old;
        Boolean keyUsed = jdbc.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM auralife.voice_feedback WHERE idempotency_key=?)",
            Boolean.class,
            key
        );
        if (Boolean.TRUE.equals(keyUsed)) {
            throw new ApiException(HttpStatus.CONFLICT,"IDEMPOTENCY_KEY_REUSED","This upload key has already been used.");
        }
        Map<String, Object> link = jdbc.query("""
                SELECT a.id AS appointment_id, a.healer_id, ts.status AS session_status,
                       COALESCE(ts.session_number, (
                           SELECT count(*)
                           FROM auralife.therapy_sessions prior
                           JOIN auralife.appointments prior_appointment
                             ON prior_appointment.id = prior.appointment_id
                           WHERE prior_appointment.case_episode_id = a.case_episode_id
                             AND prior.status = 'COMPLETED'
                             AND prior.created_at <= ts.created_at
                       )) AS session_number
                FROM auralife.therapy_sessions ts
                JOIN auralife.appointments a ON a.id = ts.appointment_id
                WHERE ts.id = ? AND a.customer_id = ? AND a.case_episode_id = ?
                """, rs -> rs.next() ? sessionLinkRowMap(rs) : null, sessionId, customerId, caseId);
        if(link==null)throw new ApiException(HttpStatus.NOT_FOUND,"SESSION_NOT_FOUND","The selected session was not found for this customer and case.");
        if(!"COMPLETED".equals(link.get("sessionStatus")))throw new ApiException(HttpStatus.CONFLICT,"SESSION_NOT_COMPLETE","Feedback can be submitted after the healing session is completed.");
        Integer number = ((Number) link.get("sessionNumber")).intValue();
        UUID id=UUID.randomUUID();
        boolean transcriptionReady = workerEnabled && whisper.isEnabled();
        String initialTranscriptionStatus = transcriptionReady ? "PENDING" : "FAILED";
        String transcriptionError = transcriptionReady ? null
            : "Transcription is not configured on this server. Your original audio is retained.";
        int inserted = jdbc.update("""
            INSERT INTO auralife.voice_feedback(id,case_episode_id,therapy_session_id,checkpoint_session,language,
                customer_id,appointment_id,healer_id,submitted_by_user_id,submitted_by_role,
                recording_duration_seconds,audio_data,audio_content_type,audio_size_bytes,
                transcription_status,transcription_next_attempt_at,transcription_error,feedback_status,
                consent_accepted_at,idempotency_key,submitted_at,updated_at)
            VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,CASE WHEN ? THEN now() ELSE NULL END,?,'SUBMITTED',now(),?,now(),now())
            ON CONFLICT (idempotency_key) WHERE idempotency_key IS NOT NULL DO NOTHING
            """, id, caseId, sessionId, number, lang, customerId, link.get("appointmentId"),
            link.get("healerId"), userId, role, durationSeconds, bytes, type, bytes.length,
            initialTranscriptionStatus, transcriptionReady, transcriptionError, key);
        if (inserted == 0) {
            Map<String, Object> existing = jdbc.query("""
                SELECT id, transcription_status, submitted_at
                FROM auralife.voice_feedback WHERE idempotency_key=? AND customer_id=?
                  AND submitted_by_role='CUSTOMER'
                """, rs -> rs.next() ? voiceFeedbackIdentity(rs) : null, key, customerId);
            if (existing != null) return existing;
            throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                "This upload key has already been used.");
        }
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("customerId", customerId);
        metadata.put("caseEpisodeId", caseId);
        metadata.put("therapySessionId", sessionId);
        metadata.put("appointmentId", link.get("appointmentId"));
        metadata.put("healerId", link.get("healerId"));
        metadata.put("language", lang);
        metadata.put("recordingDurationSeconds", durationSeconds);
        metadata.put("audioSizeBytes", bytes.length);
        metadata.put("submitterRole", role);
        metadata.put("transcriptionStatus", initialTranscriptionStatus);
        audit.record(userId, "VOICE_FEEDBACK_CREATED", "VOICE_FEEDBACK", id, null,
            metadata,
            null, "SUCCESS", key, null, null);
        return Map.of("id", id, "transcriptionStatus", initialTranscriptionStatus,
            "feedbackStatus", "SUBMITTED");
    }

    public List<Map<String,Object>> own(UUID userId) {
        UUID customerId=customers.findByUserId(userId).map(customer -> customer == null ? null : customer.getId()).orElseThrow(()->new ApiException(HttpStatus.FORBIDDEN,"CUSTOMER_PROFILE_REQUIRED","A customer account is required."));
        List<Map<String, Object>> records = jdbc.queryForList("""
            SELECT vf.id,vf.case_episode_id,ce.case_ref,vf.therapy_session_id,vf.checkpoint_session,
              vf.language,vf.transcript_original,vf.transcript_corrected,vf.transcription_status,
              vf.transcription_error,vf.transcription_attempts,vf.recording_duration_seconds,
              vf.feedback_status,vf.correction_version,vf.submitted_at,h.display_name AS healer_name,
              vf.appointment_id,vf.healer_id,vf.customer_id,
              vf.audio_data IS NOT NULL AS audio_available,
              vf.submitted_by_user_id,vf.submitted_by_role
            FROM auralife.voice_feedback vf JOIN auralife.case_episodes ce ON ce.id=vf.case_episode_id
            LEFT JOIN auralife.healers h ON h.id=vf.healer_id
            WHERE vf.customer_id=? AND vf.submitted_by_role='CUSTOMER'
              AND vf.deleted_at IS NULL AND vf.feedback_status='SUBMITTED'
            ORDER BY vf.submitted_at DESC
            """,customerId);
        audit.record(userId, "VOICE_FEEDBACK_LIST_ACCESSED", "VOICE_FEEDBACK", null, null,
            Map.of("recordCount", records.size()), null, "SUCCESS", null, null, null);
        return records;
    }

    public List<Map<String,Object>> eligibleSessions(UUID userId) {
        UUID customerId=customers.findByUserId(userId).map(customer -> customer == null ? null : customer.getId()).orElseThrow(()->new ApiException(HttpStatus.FORBIDDEN,"CUSTOMER_PROFILE_REQUIRED","A customer account is required."));
        return jdbc.queryForList("""
            SELECT ts.id AS session_id,ts.session_number,a.case_episode_id,ce.case_ref,a.booking_reference,
              coalesce(ts.actual_end_at,a.scheduled_start_at) AS completed_at,h.display_name AS healer_name
            FROM auralife.therapy_sessions ts JOIN auralife.appointments a ON a.id=ts.appointment_id
            JOIN auralife.case_episodes ce ON ce.id=a.case_episode_id LEFT JOIN auralife.healers h ON h.id=a.healer_id
            WHERE a.customer_id=? AND ts.status='COMPLETED'
              AND NOT EXISTS (SELECT 1 FROM auralife.voice_feedback vf
                              WHERE vf.therapy_session_id=ts.id AND vf.customer_id=a.customer_id
                                AND vf.submitted_by_role='CUSTOMER'
                                AND vf.deleted_at IS NULL)
            ORDER BY coalesce(ts.actual_end_at,a.scheduled_start_at) DESC
            """,customerId);
    }

    public List<Map<String, Object>> eligiblePractitionerSessions(UUID userId, String role) {
        role = requirePractitionerRole(role);
        String scope = sessionAccessPredicate(role, "a", "ce");
        return jdbc.queryForList("""
            SELECT ts.id AS session_id, ts.session_number, a.case_episode_id, ce.case_ref, a.booking_reference,
                   coalesce(ts.actual_end_at, a.scheduled_start_at) AS completed_at,
                   h.display_name AS healer_name
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id = ts.appointment_id
            JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            WHERE ts.status = 'COMPLETED' AND """ + scope + """
              AND NOT EXISTS (
                  SELECT 1 FROM auralife.voice_feedback vf
                  WHERE vf.therapy_session_id = ts.id AND vf.submitted_by_user_id = ?
                    AND vf.submitted_by_role = 'CUSTOMER' AND vf.deleted_at IS NULL
                    AND vf.feedback_status = 'SUBMITTED'
              )
            ORDER BY coalesce(ts.actual_end_at, a.scheduled_start_at) DESC
            """, userId, userId);
    }

    public List<Map<String, Object>> practitionerRecords(UUID userId, String role) {
        role = requirePractitionerRole(role);
        String scope = accessPredicate(role, "vf");
        List<Map<String, Object>> records = jdbc.queryForList("""
            SELECT vf.id, vf.customer_id, vf.case_episode_id, ce.case_ref,
                   vf.appointment_id, a.booking_reference, vf.therapy_session_id,
                   vf.checkpoint_session, vf.healer_id, h.display_name AS healer_name,
                   vf.language, vf.transcript_original, vf.transcript_corrected,
                   vf.transcription_status, vf.transcription_error,
                   vf.transcription_attempts, vf.recording_duration_seconds,
                   vf.feedback_status, vf.correction_version, vf.submitted_at,
                   vf.audio_data IS NOT NULL AS audio_available,
                   vf.submitted_by_user_id, vf.submitted_by_role
            FROM auralife.voice_feedback vf
            JOIN auralife.case_episodes ce ON ce.id = vf.case_episode_id
            LEFT JOIN auralife.appointments a ON a.id = vf.appointment_id
            LEFT JOIN auralife.healers h ON h.id = vf.healer_id
            WHERE vf.submitted_by_role = 'CUSTOMER' AND vf.deleted_at IS NULL
              AND vf.feedback_status = 'SUBMITTED' AND """ + scope + """
            ORDER BY vf.submitted_at DESC
            """, userId);
        audit.record(userId, "VOICE_FEEDBACK_LIST_ACCESSED", "VOICE_FEEDBACK", null,
            null, Map.of("recordCount", records.size(), "scope", role), null, "SUCCESS",
            null, null, null);
        return records;
    }

    public boolean canAccess(UUID feedbackId, UUID userId, String role) {
        String normalizedRole = requirePractitionerRole(role);
        String scope = accessPredicate(normalizedRole, "vf");
        Boolean allowed = jdbc.queryForObject("""
            SELECT EXISTS (
                SELECT 1 FROM auralife.voice_feedback vf
                WHERE vf.id = ? AND vf.submitted_by_role = 'CUSTOMER'
                  AND vf.feedback_status = 'SUBMITTED' AND vf.deleted_at IS NULL AND """ + scope + """
            )
            """, Boolean.class, feedbackId, userId);
        return Boolean.TRUE.equals(allowed);
    }

    public void requirePractitionerAccess(UUID feedbackId, UUID userId, String role) {
        if (!canAccess(feedbackId, userId, role)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "FEEDBACK_NOT_FOUND",
                "Feedback record was not found.");
        }
    }

    public Map<String,Object> audio(UUID feedbackId, UUID customerId) {
        Map<String,Object> row=jdbc.query("SELECT audio_data,audio_content_type FROM auralife.voice_feedback WHERE id=? AND customer_id=? AND submitted_by_role='CUSTOMER' AND deleted_at IS NULL AND audio_data IS NOT NULL",
            rs -> rs.next() ? audioRowMap(rs) : null, feedbackId, customerId);
        if(row==null)throw new ApiException(HttpStatus.NOT_FOUND,"FEEDBACK_NOT_FOUND","Feedback recording was not found.");
        return row;
    }

    public Map<String,Object> customerAudio(UUID feedbackId, UUID userId) {
        UUID customerId=customers.findByUserId(userId).map(customer -> customer == null ? null : customer.getId()).orElseThrow(()->new ApiException(HttpStatus.FORBIDDEN,"CUSTOMER_PROFILE_REQUIRED","A customer account is required."));
        Map<String,Object> row=audio(feedbackId, customerId);
        audit.record(userId, "VOICE_FEEDBACK_AUDIO_ACCESSED", "VOICE_FEEDBACK", feedbackId,
            null, Map.of("access", "PLAYBACK"), null, "SUCCESS", null, null, null);
        return row;
    }

    public Map<String,Object> practitionerAudio(UUID feedbackId, UUID userId, String role) {
        role = requirePractitionerRole(role);
        String scope = accessPredicate(role, "vf");
        Map<String,Object> row=jdbc.query("""
            SELECT vf.audio_data, vf.audio_content_type FROM auralife.voice_feedback vf
            WHERE vf.id=? AND vf.submitted_by_role='CUSTOMER'
              AND vf.feedback_status='SUBMITTED' AND vf.deleted_at IS NULL
              AND vf.audio_data IS NOT NULL AND """ + scope,
            rs -> rs.next() ? audioRowMap(rs) : null,
            feedbackId, userId);
        if(row==null)throw new ApiException(HttpStatus.NOT_FOUND,"FEEDBACK_NOT_FOUND","Feedback recording was not found.");
        audit.record(userId, "VOICE_FEEDBACK_AUDIO_ACCESSED", "VOICE_FEEDBACK", feedbackId,
            null, Map.of("access", "PLAYBACK"), null, "SUCCESS", null, null, null);
        return row;
    }

    public Map<String,Object> adminAudio(UUID feedbackId, UUID userId) {
        Map<String,Object> row=jdbc.query("SELECT audio_data,audio_content_type FROM auralife.voice_feedback WHERE id=? AND submitted_by_role='CUSTOMER' AND feedback_status='SUBMITTED' AND deleted_at IS NULL AND audio_data IS NOT NULL",
            rs -> rs.next() ? audioRowMap(rs) : null, feedbackId);
        if(row==null)throw new ApiException(HttpStatus.NOT_FOUND,"FEEDBACK_NOT_FOUND","Feedback recording was not found.");
        audit.record(userId, "VOICE_FEEDBACK_AUDIO_ACCESSED", "VOICE_FEEDBACK", feedbackId,
            null, Map.of("access", "DOWNLOAD"), null, "SUCCESS", null, null, null);
        return row;
    }

    @Transactional
    public void deleteCustomerFeedback(UUID feedbackId, UUID userId) {
        UUID customerId=customers.findByUserId(userId).map(customer -> customer == null ? null : customer.getId()).orElseThrow(()->new ApiException(HttpStatus.FORBIDDEN,"CUSTOMER_PROFILE_REQUIRED","A customer account is required."));
        int changed = jdbc.update("""
            UPDATE auralife.voice_feedback
            SET feedback_status='DELETED', deleted_at=now(), deleted_by_user_id=?, updated_at=now()
            WHERE id=? AND customer_id=? AND submitted_by_role='CUSTOMER' AND deleted_at IS NULL
            """, userId, feedbackId, customerId);
        if (changed == 0) throw new ApiException(HttpStatus.NOT_FOUND, "FEEDBACK_NOT_FOUND",
            "Feedback record was not found or cannot be managed by this account.");
        audit.record(userId, "VOICE_FEEDBACK_DELETED", "VOICE_FEEDBACK", feedbackId,
            Map.of("feedbackStatus", "SUBMITTED"), Map.of("feedbackStatus", "DELETED"),
            "Customer removed feedback from their history; audio is retained by policy.",
            "SUCCESS", null, null, null);
    }

    @Transactional
    public void deletePractitionerFeedback(UUID feedbackId, UUID userId, String role) {
        role = requirePractitionerRole(role);
        String scope = accessPredicate(role, "vf");
        int changed = jdbc.update("""
            UPDATE auralife.voice_feedback AS vf
            SET feedback_status='DELETED', deleted_at=now(), deleted_by_user_id=?, updated_at=now()
            WHERE vf.id=? AND vf.submitted_by_role <> 'CUSTOMER'
              AND vf.submitted_by_user_id=? AND vf.deleted_at IS NULL AND """ + scope,
            userId, feedbackId, userId, userId);
        if (changed == 0) throw new ApiException(HttpStatus.NOT_FOUND, "FEEDBACK_NOT_FOUND",
            "Feedback record was not found or cannot be managed by this account.");
        audit.record(userId, "VOICE_FEEDBACK_DELETED", "VOICE_FEEDBACK", feedbackId,
            Map.of("feedbackStatus", "SUBMITTED"), Map.of("feedbackStatus", "DELETED"),
            "Practitioner removed their feedback from history; audio is retained by policy.",
            "SUCCESS", null, null, null);
    }

    @Transactional
    public void deleteAsAdmin(UUID feedbackId, UUID userId) {
        int changed = jdbc.update("""
            UPDATE auralife.voice_feedback
            SET feedback_status='DELETED', deleted_at=now(), deleted_by_user_id=?, updated_at=now()
            WHERE id=? AND submitted_by_role='CUSTOMER' AND deleted_at IS NULL
              AND feedback_status='SUBMITTED'
            """, userId, feedbackId);
        if (changed == 0) throw new ApiException(HttpStatus.NOT_FOUND, "FEEDBACK_NOT_FOUND",
            "Feedback record was not found or has already been deleted.");
        audit.record(userId, "VOICE_FEEDBACK_DELETED", "VOICE_FEEDBACK", feedbackId,
            Map.of("feedbackStatus", "SUBMITTED"), Map.of("feedbackStatus", "DELETED"),
            "Administrator removed feedback from active history; audio is retained by policy.",
            "SUCCESS", null, null, null);
    }

    public void requireCustomerAccess(UUID feedbackId, UUID userId) {
        UUID customerId=customers.findByUserId(userId).map(customer -> customer == null ? null : customer.getId()).orElseThrow(()->new ApiException(HttpStatus.FORBIDDEN,"CUSTOMER_PROFILE_REQUIRED","A customer account is required."));
        Boolean allowed = jdbc.queryForObject("""
            SELECT EXISTS (SELECT 1 FROM auralife.voice_feedback
            WHERE id=? AND customer_id=? AND submitted_by_role='CUSTOMER'
              AND deleted_at IS NULL)
            """, Boolean.class, feedbackId, customerId);
        if (!Boolean.TRUE.equals(allowed)) throw new ApiException(HttpStatus.NOT_FOUND,
            "FEEDBACK_NOT_FOUND", "Feedback record was not found.");
    }

    private static Map<String, Object> sessionLinkRowMap(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("appointmentId", rs.getObject("appointment_id", UUID.class));
        row.put("healerId", rs.getObject("healer_id", UUID.class));
        row.put("sessionStatus", rs.getString("session_status"));
        row.put("sessionNumber", rs.getObject("session_number", Integer.class));
        return row;
    }

    private static Map<String, Object> audioRowMap(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("data", rs.getBytes("audio_data"));
        row.put("contentType", rs.getString("audio_content_type"));
        return row;
    }

    private static Map<String, Object> voiceFeedbackIdentity(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getObject("id", UUID.class));
        row.put("transcriptionStatus", rs.getString("transcription_status"));
        Object submittedAt = rs.getObject("submitted_at");
        if (submittedAt != null) row.put("submittedAt", submittedAt);
        return row;
    }

    private static String sessionAccessPredicate(String role, String appointmentAlias, String caseAlias) {
        return switch (role) {
            case "HEALER" -> """
                EXISTS (
                    SELECT 1 FROM auralife.healers h
                    JOIN auralife.user_roles ur ON ur.user_id=h.user_id
                    JOIN auralife.roles r ON r.id=ur.role_id AND r.code='HEALER'
                    JOIN auralife.case_assignment_history cah ON cah.healer_id=h.id
                    WHERE h.user_id=? AND h.id=%s.healer_id
                      AND cah.case_episode_id=%s.id AND cah.unassigned_at IS NULL
                )
                """.formatted(appointmentAlias, caseAlias);
            case "LEAD_PRACTITIONER" -> """
                EXISTS (
                    SELECT 1 FROM auralife.user_roles ur
                    JOIN auralife.roles r ON r.id=ur.role_id AND r.code='LEAD_PRACTITIONER'
                    WHERE ur.user_id=?
                )
                AND EXISTS (
                    SELECT 1 FROM auralife.case_assignment_history cah
                    JOIN auralife.healers h ON h.id=cah.healer_id AND h.active=true
                    WHERE cah.case_episode_id=%s.id AND cah.unassigned_at IS NULL
                )
                """.formatted(caseAlias);
            default -> throw new ApiException(HttpStatus.FORBIDDEN, "VOICE_FEEDBACK_ROLE_REQUIRED",
                "Only authorized practitioners can access practitioner feedback.");
        };
    }

    private static String accessPredicate(String role, String feedbackAlias) {
        return switch (role) {
            case "HEALER" -> """
                EXISTS (
                    SELECT 1 FROM auralife.healers h
                    JOIN auralife.user_roles ur ON ur.user_id=h.user_id
                    JOIN auralife.roles r ON r.id=ur.role_id AND r.code='HEALER'
                    JOIN auralife.case_assignment_history cah ON cah.healer_id=h.id
                    WHERE h.user_id=? AND h.id=%s.healer_id
                      AND cah.case_episode_id=%s.case_episode_id AND cah.unassigned_at IS NULL
                )
                """.formatted(feedbackAlias, feedbackAlias);
            case "LEAD_PRACTITIONER" -> """
                EXISTS (
                    SELECT 1 FROM auralife.user_roles ur
                    JOIN auralife.roles r ON r.id=ur.role_id AND r.code='LEAD_PRACTITIONER'
                    WHERE ur.user_id=?
                )
                AND EXISTS (
                    SELECT 1 FROM auralife.case_assignment_history cah
                    JOIN auralife.healers h ON h.id=cah.healer_id AND h.active=true
                    WHERE cah.case_episode_id=%s.case_episode_id AND cah.unassigned_at IS NULL
                )
                """.formatted(feedbackAlias);
            default -> throw new ApiException(HttpStatus.FORBIDDEN, "VOICE_FEEDBACK_ROLE_REQUIRED",
                "Only authorized practitioners can access practitioner feedback.");
        };
    }

    private static String requirePractitionerRole(String role) {
        String normalizedRole = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
        if (!List.of("HEALER", "LEAD_PRACTITIONER").contains(normalizedRole)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "VOICE_FEEDBACK_ROLE_REQUIRED",
                "Only authorized practitioners can access practitioner feedback.");
        }
        return normalizedRole;
    }

    @Transactional
    public void retry(UUID userId,UUID feedbackId) {
        if (!whisper.isEnabled() || !workerEnabled) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "VOICE_TRANSCRIPTION_UNAVAILABLE",
                "Transcription is not configured on this server. Your original audio remains available.");
        }
        UUID customerId=customers.findByUserId(userId).map(customer -> customer == null ? null : customer.getId()).orElseThrow(()->new ApiException(HttpStatus.FORBIDDEN,"CUSTOMER_PROFILE_REQUIRED","A customer account is required."));
        int count=jdbc.update("""
            UPDATE auralife.voice_feedback
            SET transcription_status='PENDING', transcription_attempts=0,
                transcription_claim_token=NULL,
                transcription_next_attempt_at=now(), transcription_error=NULL, updated_at=now()
            WHERE id=? AND customer_id=? AND transcription_status='FAILED'
              AND submitted_by_role='CUSTOMER' AND feedback_status='SUBMITTED'
              AND deleted_at IS NULL AND audio_data IS NOT NULL
            """, feedbackId, customerId);
        if(count==0)throw new ApiException(HttpStatus.CONFLICT,"FEEDBACK_RETRY_UNAVAILABLE","Only your failed transcription can be retried.");
        audit.record(userId, "VOICE_FEEDBACK_TRANSCRIPTION_RETRY_REQUESTED", "VOICE_FEEDBACK",
            feedbackId, Map.of("transcriptionStatus", "FAILED"),
            Map.of("transcriptionStatus", "PENDING"), null, "SUCCESS", null, null, null);
    }

    @Transactional
    public void retryPractitioner(UUID feedbackId, UUID userId, String role) {
        if (!whisper.isEnabled() || !workerEnabled) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "VOICE_TRANSCRIPTION_UNAVAILABLE",
                "Transcription is not configured on this server. The original audio remains available.");
        }
        role = requirePractitionerRole(role);
        String scope = accessPredicate(role, "vf");
        int changed = jdbc.update("""
            UPDATE auralife.voice_feedback AS vf
            SET transcription_status='PENDING', transcription_attempts=0,
                transcription_claim_token=NULL,
                transcription_next_attempt_at=now(), transcription_error=NULL, updated_at=now()
            WHERE vf.id=? AND vf.submitted_by_role='CUSTOMER'
              AND vf.feedback_status='SUBMITTED'
              AND vf.transcription_status='FAILED' AND vf.audio_data IS NOT NULL
              AND vf.deleted_at IS NULL AND """ + scope,
            feedbackId, userId);
        if (changed == 0) throw new ApiException(HttpStatus.CONFLICT,
            "FEEDBACK_RETRY_UNAVAILABLE", "Only failed feedback within your authorized sessions can be retried.");
        audit.record(userId, "VOICE_FEEDBACK_TRANSCRIPTION_RETRY_REQUESTED",
            "VOICE_FEEDBACK", feedbackId, Map.of("transcriptionStatus", "FAILED"),
            Map.of("transcriptionStatus", "PENDING"), null, "SUCCESS", null, null, null);
    }

    @Scheduled(fixedDelay=15000)
    public void processOnePending() {
        if(!workerEnabled || !whisper.isEnabled())return;
        jdbc.update("""
            UPDATE auralife.voice_feedback
            SET transcription_status='PENDING', transcription_claim_token=NULL,
                transcription_next_attempt_at=now(), updated_at=now()
            WHERE transcription_status='PROCESSING' AND updated_at < now()-interval '3 minutes'
            """);
        Map<String,Object> row=jdbc.query("""
            UPDATE auralife.voice_feedback
            SET transcription_status='PROCESSING', transcription_claim_token=gen_random_uuid(),
                transcription_error=NULL, updated_at=now()
            WHERE id = (
                SELECT id FROM auralife.voice_feedback
                WHERE transcription_status='PENDING' AND audio_data IS NOT NULL
                  AND deleted_at IS NULL
                  AND coalesce(transcription_next_attempt_at, now()) <= now()
                ORDER BY coalesce(transcription_next_attempt_at, submitted_at), submitted_at
                FOR UPDATE SKIP LOCKED LIMIT 1
            )
            RETURNING id,audio_data,audio_content_type,language,
                      transcription_attempts,transcription_claim_token
            """,rs->{
                if (!rs.next()) return null;
                Map<String, Object> claimed = new LinkedHashMap<>();
                claimed.put("id", rs.getObject("id", UUID.class));
                claimed.put("data", rs.getBytes("audio_data"));
                claimed.put("type", rs.getString("audio_content_type"));
                claimed.put("language", rs.getString("language"));
                claimed.put("attempts", rs.getInt("transcription_attempts"));
                claimed.put("claimToken", rs.getObject("transcription_claim_token", UUID.class));
                return claimed;
            });
        if(row==null)return;
        UUID id=(UUID)row.get("id");
        String lang=switch(String.valueOf(row.get("language"))){case "TA"->"ta";case "HI"->"hi";default->"en";};
        VoiceTranscriptionResponse result;
        try {
            result = whisper.transcribe(
                new AudioMultipartFile((byte[]) row.get("data"), String.valueOf(row.get("type"))), lang);
        } catch(RuntimeException failure) {
            int attempts = ((Number) row.get("attempts")).intValue() + 1;
            boolean retry = attempts < MAX_TRANSCRIPTION_ATTEMPTS;
            String message = failure instanceof ApiException
                ? failure.getMessage()
                : "Transcription failed. Retry when the transcription service is available.";
            int delaySeconds = attempts == 1 ? 15 : 60;
            int changed = jdbc.update("""
                UPDATE auralife.voice_feedback
                SET transcription_attempts=?,
                    transcription_status=?,
                    transcription_claim_token=NULL,
                    transcription_next_attempt_at=CASE WHEN ? THEN now() + (? * interval '1 second') ELSE NULL END,
                    transcription_error=?, updated_at=now()
                WHERE id=? AND transcription_status='PROCESSING' AND transcription_claim_token=?
                """, attempts, retry ? "PENDING" : "FAILED", retry, delaySeconds,
                message, id, row.get("claimToken"));
            LOGGER.warn("Voice feedback transcription failed for {} on attempt {} ({})",
                id, attempts, failure.getClass().getSimpleName());
            if (changed > 0) {
                audit.record(null, "VOICE_FEEDBACK_TRANSCRIPTION_FAILED",
                    "VOICE_FEEDBACK", id, Map.of("transcriptionStatus", "PROCESSING"),
                    Map.of("transcriptionStatus", retry ? "PENDING" : "FAILED",
                        "attempt", attempts, "error", message),
                    null, "FAILURE", null, null, null);
            }
            return;
        }
        int attempts = ((Number) row.get("attempts")).intValue() + 1;
        int completed = jdbc.update("""
            UPDATE auralife.voice_feedback
            SET transcript_original=?, transcription_attempts=?, transcription_status='SUCCEEDED',
                transcription_claim_token=NULL, transcription_next_attempt_at=NULL,
                transcription_error=NULL, updated_at=now()
            WHERE id=? AND transcription_status='PROCESSING' AND transcription_claim_token=?
            """, result.transcript(), attempts, id, row.get("claimToken"));
        if (completed > 0) {
            audit.record(null, "VOICE_FEEDBACK_TRANSCRIPTION_SUCCEEDED",
                "VOICE_FEEDBACK", id, Map.of("transcriptionStatus", "PROCESSING"),
                Map.of("transcriptionStatus", "SUCCEEDED", "provider", result.provider()),
                null, "SUCCESS", null, null, null);
        }
    }

    @Scheduled(cron = "0 25 2 * * *", zone = "Asia/Kolkata")
    @Transactional
    public void purgeExpiredAudio() {
        if (audioRetentionDays <= 0) return;
        List<Map<String, Object>> purged = jdbc.query("""
            UPDATE auralife.voice_feedback
            SET audio_data=NULL, audio_content_type=NULL, audio_retention_expired_at=now(), updated_at=now()
            WHERE id IN (
                SELECT id FROM auralife.voice_feedback
                WHERE audio_data IS NOT NULL AND submitted_at < now() - (? * interval '1 day')
                ORDER BY submitted_at
                FOR UPDATE SKIP LOCKED LIMIT 100
            )
            RETURNING id, submitted_by_user_id
            """, (rs, rowNum) -> {
                Map<String, Object> item = new LinkedHashMap<>(2);
                item.put("id", rs.getObject("id", UUID.class));
                item.put("purgeRowNumber", rowNum);
                return item;
            }, audioRetentionDays);
        for (Map<String, Object> record : purged) {
            audit.record(null, "VOICE_FEEDBACK_AUDIO_PURGED_RETENTION",
                "VOICE_FEEDBACK", (UUID) record.get("id"), Map.of("audioRetained", true),
                Map.of("audioRetained", false, "retentionDays", audioRetentionDays),
                "Configured audio retention period elapsed.", "SUCCESS", null, null, null);
        }
    }

    private static final class AudioMultipartFile implements MultipartFile {
        private final byte[] bytes; private final String contentType;
        private AudioMultipartFile(byte[] bytes,String contentType){this.bytes=bytes;this.contentType=contentType;}
        @Override public String getName(){return "file";}
        @Override public String getOriginalFilename(){return "feedback-audio";}
        @Override public String getContentType(){return contentType;}
        @Override public boolean isEmpty(){return bytes.length==0;}
        @Override public long getSize(){return bytes.length;}
        @Override public byte[] getBytes(){return bytes.clone();}
        @Override public InputStream getInputStream(){return new ByteArrayInputStream(bytes);}
        @Override public void transferTo(java.io.File dest)throws IOException{
            java.nio.file.Files.write(dest.toPath(), bytes);
        }
    }
}
