package com.auralife.api.service;

import com.auralife.api.dto.PublicFeedbackSubmitRequest;
import com.auralife.api.dto.SelfCareCompletionRequest;
import com.auralife.api.dto.SelfCareRecommendationRequest;
import com.auralife.api.exception.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SelfCareAutomationService {
    private final JdbcTemplate jdbc;
    private final AuditTrailService audit;

    public SelfCareAutomationService(JdbcTemplate jdbc, AuditTrailService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Transactional
    public Map<String, Object> createRecommendation(SelfCareRecommendationRequest request,
        UUID actorId, boolean requireApproval) {
        validateRecommendation(request);
        UUID healerId = healerId(actorId);
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO auralife.self_care_recommendations(
              id,customer_id,case_episode_id,therapy_session_id,healer_id,
              created_by_user_id,title,description,instructions,frequency,weekdays,
              reminder_time,timezone,start_date,end_date,language,approval_status,
              active_status
            ) VALUES(?,?,?,?,?,?,?,?,?,?::smallint[],?,?,?,?,?,?,?,?)
            """, id, request.customerId(), request.caseEpisodeId(), request.therapySessionId(),
            request.healerId() == null ? healerId : request.healerId(),
            actorId, request.title().trim(), request.description(),
            request.instructions().trim(), request.frequency().trim().toUpperCase(Locale.ROOT),
            request.weekdays() == null ? "{}" :
                "{" + String.join(",", request.weekdays().stream()
                    .map(String::valueOf).toList()) + "}",
            request.reminderTime(), request.timezone() == null || request.timezone().isBlank()
                ? "Asia/Kolkata" : request.timezone().trim(),
            request.startDate(), request.endDate(),
            request.language().trim().toUpperCase(Locale.ROOT),
            requireApproval ? "PENDING" : "APPROVED", "ACTIVE");
        audit.record(actorId, "SELF_CARE_RECOMMENDATION_CREATED",
            "SELF_CARE_RECOMMENDATION", id, null,
            Map.of("customerId", request.customerId(),
                "approvalStatus", requireApproval ? "PENDING" : "APPROVED"),
            null, "SUCCESS", null, null, null);
        return recommendation(id, actorId);
    }

    @Transactional
    public Map<String, Object> approveRecommendation(UUID id, UUID actorId,
        boolean approve, String comment) {
        UUID healerId = healerId(actorId);
        Boolean isAdmin = isAdmin(actorId);
        if (!isAdmin && !Boolean.TRUE.equals(jdbc.queryForObject("""
            SELECT EXISTS (
              SELECT 1 FROM auralife.self_care_recommendations r
              WHERE r.id=? AND r.healer_id=?)
            """, Boolean.class, id, healerId))) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SELF_CARE_NOT_FOUND",
                "The recommendation was not found.");
        }
        int changed = jdbc.update("""
            UPDATE auralife.self_care_recommendations
            SET approval_status=?, active_status=?, approval_comment=?,
                approved_by_user_id=?, approved_at=now(), updated_at=now()
            WHERE id=?
            """, approve ? "APPROVED" : "REJECTED",
            approve ? "ACTIVE" : "PAUSED", comment, actorId, id);
        if (changed == 0) throw new ApiException(HttpStatus.NOT_FOUND,
            "SELF_CARE_NOT_FOUND", "The recommendation was not found.");
        return recommendation(id, actorId);
    }

    @Transactional
    public Map<String, Object> updateStatus(UUID id, UUID actorId, String status) {
        String normalized = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!List.of("ACTIVE", "PAUSED", "COMPLETED", "CANCELLED").contains(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SELF_CARE_STATUS",
                "Choose Active, Paused, Completed or Cancelled.");
        }
        UUID healerId = healerId(actorId);
        int changed = jdbc.update("""
            UPDATE auralife.self_care_recommendations r
            SET active_status=?, approval_status=CASE WHEN ?='PAUSED' THEN 'PAUSED'
                ELSE r.approval_status END, updated_at=now()
            WHERE r.id=? AND r.healer_id=?
            """, normalized, normalized, id, healerId);
        if (changed == 0) throw new ApiException(HttpStatus.NOT_FOUND,
            "SELF_CARE_NOT_FOUND", "The recommendation was not found.");
        return recommendation(id, actorId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> healerList(UUID actorId) {
        UUID healerId = healerId(actorId);
        return jdbc.queryForList("""
            SELECT r.*, c.full_name AS customer_name, ce.case_ref
            FROM auralife.self_care_recommendations r
            JOIN auralife.customers c ON c.id=r.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id=r.case_episode_id
            WHERE r.healer_id=? ORDER BY r.created_at DESC
            """, healerId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> customerList(UUID actorId) {
        UUID customerId = customerId(actorId);
        return jdbc.queryForList("""
            SELECT r.*, h.display_name AS healer_name
            FROM auralife.self_care_recommendations r
            LEFT JOIN auralife.healers h ON h.id=r.healer_id
            WHERE r.customer_id=? AND r.approval_status='APPROVED'
              AND r.active_status='ACTIVE'
              AND r.start_date<=CURRENT_DATE
              AND (r.end_date IS NULL OR r.end_date>=CURRENT_DATE)
            ORDER BY r.reminder_time NULLS LAST, r.created_at DESC
            """, customerId);
    }

    @Transactional
    public Map<String, Object> complete(UUID recommendationId, UUID actorId,
        SelfCareCompletionRequest request) {
        UUID customerId = customerId(actorId);
        String status = request.status().trim().toUpperCase(Locale.ROOT);
        if (!List.of("COMPLETED", "SKIPPED", "UNABLE").contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_COMPLETION_STATUS",
                "Choose Completed, Skipped or Unable to Complete.");
        }
        LocalDate date = request.activityDate() == null ? LocalDate.now(ZoneId.of("Asia/Kolkata"))
            : request.activityDate();
        int changed = jdbc.update("""
            INSERT INTO auralife.self_care_completions(
              recommendation_id,customer_id,occurrence_id,activity_date,status,optional_feedback
            )
            SELECT ?,?, ?,?, ?,?
            WHERE EXISTS (
              SELECT 1 FROM auralife.self_care_recommendations r
              WHERE r.id=? AND r.customer_id=? AND r.approval_status='APPROVED'
            )
            ON CONFLICT (recommendation_id, customer_id, activity_date)
            DO UPDATE SET status=EXCLUDED.status,
                          optional_feedback=EXCLUDED.optional_feedback,
                          occurrence_id=EXCLUDED.occurrence_id,
                          recorded_at=now()
            """, recommendationId, customerId, request.occurrenceId(), date, status,
            request.optionalFeedback(), recommendationId, customerId);
        if (changed == 0) throw new ApiException(HttpStatus.NOT_FOUND,
            "SELF_CARE_NOT_FOUND", "The recommendation was not found.");
        audit.record(actorId, "SELF_CARE_ACTIVITY_RECORDED",
            "SELF_CARE_RECOMMENDATION", recommendationId, null,
            Map.of("activityDate", date.toString(), "status", status),
            null, "SUCCESS", null, null, null);
        return Map.of("recommendationId", recommendationId, "activityDate", date,
            "status", status);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> customerSummary(UUID actorId) {
        UUID customerId = customerId(actorId);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        Map<String, Object> summary = jdbc.queryForMap("""
            SELECT
              count(*) FILTER (WHERE activity_date=? ) AS today_count,
              count(*) FILTER (WHERE activity_date>=? AND activity_date<=? ) AS week_count,
              count(*) FILTER (WHERE activity_date>=? AND status='COMPLETED') AS completed_count
            FROM auralife.self_care_completions
            WHERE customer_id=? 
            """, today, today.minusDays(6), today, today.minusDays(6), customerId);
        summary.put("history", jdbc.queryForList("""
            SELECT sc.*, r.title
            FROM auralife.self_care_completions sc
            JOIN auralife.self_care_recommendations r ON r.id=sc.recommendation_id
            WHERE sc.customer_id=? ORDER BY sc.activity_date DESC, sc.recorded_at DESC
            LIMIT 100
            """, customerId));
        return summary;
    }

    @Scheduled(fixedDelayString = "${app.selfcare.reminder-delay-ms:60000}")
    @Transactional
    public void processReminders() {
        List<Map<String, Object>> recommendations = jdbc.queryForList("""
            SELECT r.*, c.full_name, c.guest_email, c.phone_e164,
                   array_to_string(r.weekdays, ',') AS weekdays_text,
                   cp.channel, cp.enabled, cp.preferred_language,
                   cp.quiet_hours_start, cp.quiet_hours_end
            FROM auralife.self_care_recommendations r
            JOIN auralife.customers c ON c.id=r.customer_id
            LEFT JOIN auralife.communication_preferences cp
              ON cp.customer_id=r.customer_id AND cp.channel='IN_APP'
            WHERE r.active_status='ACTIVE' AND r.approval_status='APPROVED'
              AND r.start_date<=CURRENT_DATE
              AND (r.end_date IS NULL OR r.end_date>=CURRENT_DATE)
              AND r.reminder_time IS NOT NULL
            """);
        Instant now = Instant.now();
        for (Map<String, Object> row : recommendations) {
            if (!Boolean.TRUE.equals(row.get("enabled")) && row.get("enabled") != null) continue;
            LocalDate date = LocalDate.now(ZoneId.of("Asia/Kolkata"));
            String weekdaysText = (String) row.get("weekdays_text");
            List<Integer> weekdays = weekdaysText == null || weekdaysText.isBlank()
                ? List.of() : java.util.Arrays.stream(weekdaysText.split(","))
                    .map(value -> value == null ? "" : value.trim()).filter(v -> !v.isEmpty())
                    .map(Integer::valueOf).toList();
            if ("SPECIFIC_WEEKDAYS".equals(row.get("frequency")) &&
                (weekdays.isEmpty() ||
                 !weekdays.contains(date.getDayOfWeek().getValue()))) continue;
            LocalTime time = (LocalTime) row.get("reminder_time");
            Instant scheduled = time.atDate(date).atZone(ZoneId.of("Asia/Kolkata")).toInstant();
            if (scheduled.isAfter(now.plusSeconds(60)) || scheduled.isBefore(now.minusSeconds(1800))) continue;
            UUID id = (UUID) row.get("id");
            String key = "self-care:" + id + ":" + date;
            if (jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM auralife.self_care_reminder_occurrences WHERE idempotency_key=?)",
                Boolean.class, key)) continue;
            UUID notificationId = UUID.randomUUID();
            jdbc.update("""
                INSERT INTO auralife.notification_deliveries(
                  id,customer_id,case_episode_id,session_id,channel,event_type,
                  recipient,subject,text_body,status,category,source,template_code,
                  idempotency_key,scheduled_at,next_attempt_at,consent_snapshot
                ) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,now(),'{}'::jsonb)
                """, notificationId, row.get("customer_id"), row.get("case_episode_id"),
                row.get("therapy_session_id"), "IN_APP", "SELF_CARE_REMINDER",
                "portal:" + row.get("customer_id"), "Self-care reminder",
                row.get("title") + ": " + row.get("instructions"), "QUEUED",
                "SELF_CARE_REMINDER", "AUTOMATION", "SELF_CARE_REMINDER",
                "in-app:self-care:" + id + ":" + date, scheduled);
            jdbc.update("""
                INSERT INTO auralife.self_care_reminder_occurrences(
                  recommendation_id,scheduled_at,idempotency_key,notification_id,status
                ) VALUES(?,?,?,?,?)
                """, id, scheduled, key, notificationId, "SCHEDULED");
        }
    }

    @Transactional
    public Map<String, Object> createPublicFeedbackLink(UUID sessionId, UUID caseId,
        String language, UUID actorId) {
        UUID healerId = healerId(actorId);
        UUID customerId = jdbc.query("""
            SELECT a.customer_id
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            WHERE ts.id=? AND a.case_episode_id=? AND a.healer_id=?
              AND ts.status='COMPLETED'
            """, rs -> rs.next() ? rs.getObject("customer_id", UUID.class) : null,
            sessionId, caseId, healerId);
        if (customerId == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND",
                "The completed session was not found.");
        }
        return createPublicFeedbackLink(sessionId, caseId, customerId, language, actorId);
    }

    @Transactional
    public Map<String, Object> createPublicFeedbackLink(UUID sessionId, UUID caseId,
        UUID customerId, String language, UUID actorId) {
        String token = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(randomBytes(32));
        String hash = sha256(token);
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO auralife.voice_feedback_links(
              id,token_hash,customer_id,case_episode_id,therapy_session_id,
              preferred_language,expires_at
            ) VALUES(?,?,?,?,?,?,now()+interval '72 hours')
            """, id, hash, customerId, caseId, sessionId,
            language.trim().toUpperCase(Locale.ROOT));
        audit.record(actorId, "VOICE_FEEDBACK_LINK_CREATED",
            "VOICE_FEEDBACK_LINK", id, null,
            Map.of("sessionId", sessionId, "expiresInHours", 72),
            null, "SUCCESS", null, null, null);
        return Map.of("id", id, "token", token, "expiresInHours", 72);
    }

    @Transactional
    public Map<String, Object> submitPublicFeedback(String token,
        PublicFeedbackSubmitRequest request) {
        Map<String, Object> link = jdbc.query("""
            SELECT * FROM auralife.voice_feedback_links
            WHERE token_hash=? AND submitted_at IS NULL
              AND cancelled_at IS NULL AND expires_at>now()
            """, rs -> rs.next() ? Map.of(
                "id", rs.getObject("id", UUID.class),
                "customerId", rs.getObject("customer_id", UUID.class),
                "caseId", rs.getObject("case_episode_id", UUID.class),
                "sessionId", rs.getObject("therapy_session_id", UUID.class),
                "preferredLanguage", rs.getString("preferred_language")
            ) : null, sha256(token));
        if (link == null) throw new ApiException(HttpStatus.GONE,
            "FEEDBACK_LINK_INVALID", "This feedback link is invalid or has expired.");
        if (!request.voiceConsent() && (request.writtenFeedback() == null
            || request.writtenFeedback().isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FEEDBACK_REQUIRED",
                "Submit written feedback or provide voice consent.");
        }
        String language = request.language() == null
            ? (String) link.get("preferredLanguage")
            : request.language().trim().toUpperCase(Locale.ROOT);
        if (!List.of("EN", "TA", "HI").contains(language)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VOICE_LANGUAGE_INVALID",
                "Choose English, Tamil or Hindi.");
        }
        UUID feedbackId = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO auralife.voice_feedback(
              id,case_episode_id,therapy_session_id,language,customer_id,
              written_feedback,answers,transcription_status,feedback_status,
              transcription_consent,consent_accepted_at,submitted_at,updated_at,
              submitted_by_role
            ) VALUES(?,?,?,?,?,?,?::jsonb,?,?,?,?,?,?,?)
            """, feedbackId, link.get("caseId"), link.get("sessionId"), language,
            link.get("customerId"), request.writtenFeedback(),
            "{}" , "FAILED", "SUBMITTED", request.transcriptionConsent(),
            request.voiceConsent() ? java.sql.Timestamp.from(Instant.now()) : null,
            java.sql.Timestamp.from(Instant.now()), java.sql.Timestamp.from(Instant.now()),
            "CUSTOMER");
        jdbc.update("""
            UPDATE auralife.voice_feedback_links
            SET submitted_at=now(),updated_at=now() WHERE id=?
            """, link.get("id"));
        return Map.of("id", feedbackId, "feedbackStatus", "SUBMITTED");
    }

    private void validateRecommendation(SelfCareRecommendationRequest request) {
        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE",
                "End date cannot be before start date.");
        }
        if (!List.of("DAILY", "WEEKLY", "SPECIFIC_WEEKDAYS", "CUSTOM")
            .contains(request.frequency().trim().toUpperCase(Locale.ROOT))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FREQUENCY",
                "Choose Daily, Weekly, Specific weekdays or Custom.");
        }
        if (!List.of("EN", "TA", "HI")
            .contains(request.language().trim().toUpperCase(Locale.ROOT))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LANGUAGE",
                "Choose English, Tamil or Hindi.");
        }
    }

    private Map<String, Object> recommendation(UUID id, UUID actorId) {
        Map<String, Object> row = jdbc.queryForMap("""
            SELECT r.*, c.full_name AS customer_name
            FROM auralife.self_care_recommendations r
            JOIN auralife.customers c ON c.id=r.customer_id
            WHERE r.id=?
            """, id);
        audit.record(actorId, "SELF_CARE_RECOMMENDATION_VIEWED",
            "SELF_CARE_RECOMMENDATION", id, null, Map.of(), null, "SUCCESS",
            null, null, null);
        return row;
    }

    private UUID customerId(UUID actorId) {
        UUID id = jdbc.query("""
            SELECT id FROM auralife.customers WHERE user_id=?
            """, rs -> rs.next() ? rs.getObject("id", UUID.class) : null, actorId);
        if (id == null) throw new ApiException(HttpStatus.FORBIDDEN,
            "CUSTOMER_PROFILE_REQUIRED", "A customer account is required.");
        return id;
    }

    private UUID healerId(UUID actorId) {
        UUID id = jdbc.query("""
            SELECT id FROM auralife.healers WHERE user_id=?
            """, rs -> rs.next() ? rs.getObject("id", UUID.class) : null, actorId);
        if (id == null) throw new ApiException(HttpStatus.FORBIDDEN,
            "HEALER_PROFILE_REQUIRED", "An authorized healer account is required.");
        return id;
    }

    private Boolean isAdmin(UUID actorId) {
        Boolean admin = jdbc.query("""
            SELECT EXISTS(
              SELECT 1 FROM auralife.users u
              JOIN auralife.user_roles ur ON ur.user_id=u.id
              JOIN auralife.roles r ON r.id=ur.role_id
              WHERE u.id=? AND r.name='ADMIN'
            )
            """, rs -> rs.next() ? rs.getBoolean(1) : false, actorId);
        return Boolean.TRUE.equals(admin);
    }

    private static byte[] randomBytes(int count) {
        byte[] bytes = new byte[count];
        new SecureRandom().nextBytes(bytes);
        return bytes;
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return Base64.getEncoder().encodeToString(
                digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not secure feedback token.", exception);
        }
    }
}
