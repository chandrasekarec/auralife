package com.auralife.api.service;

import com.auralife.api.dto.AdminSessionEntryCorrectionRequest;
import com.auralife.api.dto.AdminSessionReopenRequest;
import com.auralife.api.exception.ApiException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminSessionEntryService {
    private final JdbcTemplate jdbc;
    private final EncryptedHealerNoteService encryptedNotes;

    public AdminSessionEntryService(JdbcTemplate jdbc, EncryptedHealerNoteService encryptedNotes) {
        this.jdbc = jdbc;
        this.encryptedNotes = encryptedNotes;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> entry(UUID sessionId) {
        Map<String, Object> session = session(sessionId, false);
        List<byte[]> payloads = jdbc.query(
            "SELECT encrypted_payload FROM auralife.healer_session_entries WHERE therapy_session_id=?",
            (rs, row) -> rs.getBytes(1), sessionId);
        session.put("entry", payloads.isEmpty() ? Map.of() : encryptedNotes.decrypt(payloads.get(0)));
        return session;
    }

    @Transactional
    public Map<String, Object> correct(UUID sessionId, AdminSessionEntryCorrectionRequest request, UUID actorId) {
        Map<String, Object> current = session(sessionId, true);
        if (!"COMPLETED".equals(current.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_NOT_COMPLETED",
                "Only a completed session can be corrected by an administrator.");
        }
        Map<String, Object> payload = payload(request.conditionBefore(), request.feedbackDuring(),
            request.techniquesPerformed(), request.areasAddressed(), request.observationsDuring(),
            request.conditionAfter(), request.healerNotes(), request.nextSessionRecommendations(),
            request.followUpRequired());
        jdbc.update("""
            INSERT INTO auralife.healer_session_entries(
                therapy_session_id,encrypted_payload,encryption_key_version,status,created_by)
            VALUES (?,?,'AES-GCM-1','COMPLETED',?)
            ON CONFLICT (therapy_session_id) DO UPDATE SET
                encrypted_payload=EXCLUDED.encrypted_payload,
                encryption_key_version=EXCLUDED.encryption_key_version,
                status='COMPLETED',updated_at=now()
            """, sessionId, encryptedNotes.encrypt(payload), actorId);
        audit(actorId, "SESSION_ENTRY_ADMIN_CORRECTED", sessionId, request.reason(),
            Map.of("status", "COMPLETED"),
            Map.of("status", "COMPLETED", "documentationCorrected", true));
        return Map.of("sessionId", sessionId, "status", "COMPLETED");
    }

    @Transactional
    public Map<String, Object> reopen(UUID sessionId, AdminSessionReopenRequest request, UUID actorId) {
        Map<String, Object> current = session(sessionId, true);
        if (!"COMPLETED".equals(current.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_NOT_COMPLETED",
                "Only a completed session can be reopened.");
        }
        UUID caseId=(UUID)current.get("caseEpisodeId");
        if(caseId==null)
            throw new ApiException(HttpStatus.CONFLICT,"SESSION_CASE_REQUIRED",
                "A session must be linked to a case before it can be reopened.");
        java.time.OffsetDateTime reopenedAt=java.time.OffsetDateTime.now(com.auralife.api.time.IndiaTime.ZONE);
        jdbc.update("""
            UPDATE auralife.therapy_sessions
            SET status='IN_PROGRESS',actual_start_at=?,actual_end_at=NULL,duration_minutes=NULL,updated_at=now()
            WHERE id=?
            """, reopenedAt,sessionId);
        jdbc.update("""
            UPDATE auralife.healer_session_entries
            SET status='DRAFT',updated_at=now() WHERE therapy_session_id=?
            """, sessionId);
        jdbc.update("""
            UPDATE auralife.healing_plan_sessions
            SET status='SCHEDULED',updated_at=now()
            WHERE appointment_id=? AND status='COMPLETED'
            """, current.get("appointmentId"));
        jdbc.update("UPDATE auralife.case_episodes SET updated_at=now() WHERE id=?", caseId);
        jdbc.update("""
            INSERT INTO auralife.case_timeline(
              case_episode_id,event_type,title,description,actor_user_id,
              event_reference,source_type,source_id)
            VALUES (?,'SESSION_REOPENED','Healing session reopened',
                'An administrator reopened a completed session for correction.',?,
                ?, 'THERAPY_SESSION', ?)
            ON CONFLICT DO NOTHING
            """, caseId, actorId, "session:" + sessionId + ":reopened", sessionId);
        Map<String,Object> previous=new LinkedHashMap<>();
        previous.put("status","COMPLETED");
        previous.put("actualStartAt",current.get("actualStartAt"));
        previous.put("actualEndAt",current.get("actualEndAt"));
        Map<String,Object> next=new LinkedHashMap<>();
        next.put("status","IN_PROGRESS");next.put("actualStartAt",reopenedAt);next.put("actualEndAt",null);
        audit(actorId, "SESSION_REOPENED_BY_ADMIN", sessionId, request.reason(),
            previous,next);
        return Map.of("sessionId", sessionId, "status", "IN_PROGRESS");
    }

    private Map<String, Object> session(UUID sessionId, boolean lock) {
        String query = """
            SELECT ts.id,ts.status,ts.appointment_id,ts.case_episode_id,ts.session_number,
                   ts.actual_start_at,ts.actual_end_at,ts.duration_minutes,
                   a.customer_id,c.full_name AS customer_name,ce.case_ref,ce.title AS case_name,
                   a.booking_reference,a.session_type,COALESCE(ts.actual_start_at,a.scheduled_start_at,a.requested_start_at) AS session_date
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            JOIN auralife.customers c ON c.id=a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id=ts.case_episode_id
            WHERE ts.id=?
            """ + (lock ? " FOR UPDATE OF ts" : "");
        return jdbc.query(query, (rs, row) -> {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("sessionId", rs.getObject("id", UUID.class));
            result.put("status", rs.getString("status"));
            result.put("appointmentId", rs.getObject("appointment_id", UUID.class));
            result.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
            result.put("sessionNumber", rs.getObject("session_number"));
            result.put("actualStartAt", rs.getObject("actual_start_at"));
            result.put("actualEndAt", rs.getObject("actual_end_at"));
            result.put("durationMinutes", rs.getObject("duration_minutes"));
            result.put("customerId", rs.getObject("customer_id", UUID.class));
            result.put("customerName", rs.getString("customer_name"));
            result.put("caseRef", rs.getString("case_ref"));
            result.put("caseName", rs.getString("case_name"));
            result.put("bookingReference", rs.getString("booking_reference"));
            result.put("sessionType", rs.getString("session_type"));
            result.put("sessionDate", rs.getObject("session_date"));
            return result;
        }, sessionId).stream().findFirst().orElseThrow(() ->
            new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session was not found."));
    }

    private Map<String, Object> payload(String conditionBefore, String feedbackDuring,
        String techniquesPerformed, String areasAddressed, String observationsDuring,
        String conditionAfter, String healerNotes, String recommendations, Boolean followUpRequired) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("conditionBefore", value(conditionBefore));
        result.put("feedbackDuring", value(feedbackDuring));
        result.put("techniquesPerformed", value(techniquesPerformed));
        result.put("areasAddressed", value(areasAddressed));
        result.put("observationsDuring", value(observationsDuring));
        result.put("conditionAfter", value(conditionAfter));
        result.put("healerNotes", value(healerNotes));
        result.put("nextSessionRecommendations", value(recommendations));
        result.put("followUpRequired", Boolean.TRUE.equals(followUpRequired));
        return result;
    }

    private String value(String text) {
        return text == null ? "" : text;
    }

    private void audit(UUID actorId, String action, UUID sessionId, String reason,
        Map<String, ?> previous, Map<String, ?> next) {
        jdbc.update("""
            INSERT INTO auralife.audit_logs(
                actor_user_id,actor_role,action,resource_type,resource_id,
                previous_value,new_value,change_reason,operation_result,metadata)
            VALUES (?,'ADMIN',?,'THERAPY_SESSION',?,?::jsonb,?::jsonb,?,'SUCCESS',
                jsonb_build_object('sessionId',?))
            """, actorId, action, sessionId, json(previous), json(next), reason,
            sessionId);
    }

    private String json(Map<String, ?> value) {
        try {
            return new tools.jackson.databind.ObjectMapper().writeValueAsString(value);
        } catch (tools.jackson.core.JacksonException exception) {
            throw new IllegalArgumentException("Session audit data could not be serialized.", exception);
        }
    }
}
