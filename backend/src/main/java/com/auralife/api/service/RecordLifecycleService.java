package com.auralife.api.service;

import com.auralife.api.exception.ApiException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class RecordLifecycleService {
    private static final Set<String> RECORD_TYPES = Set.of(
        "SESSION_REPORT", "CASE_DOCUMENT", "CASE_NOTE", "HEALER_PERFORMANCE_REPORT",
        "HEALER_PAYOUT", "CHECKPOINT_REVIEW", "MAINTENANCE_RECOMMENDATION",
        "FINANCIAL_ADJUSTMENT", "EXPENSE", "OTHER");

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final AuditTrailService audit;

    public RecordLifecycleService(JdbcTemplate jdbc, ObjectMapper mapper, AuditTrailService audit) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.audit = audit;
    }

    public boolean appliesTo(String recordType) {
        return recordType != null && RECORD_TYPES.contains(recordType.trim().toUpperCase());
    }

    @Transactional
    public Map<String, Object> saveDraft(String recordType, UUID recordId, UUID actorId,
        Map<String, Object> payload, String reason) {
        String type = normalizeType(recordType);
        if (reason != null && reason.length() > 1000) {
            throw bad("LIFECYCLE_REASON_TOO_LONG", "Lifecycle version reasons cannot exceed 1000 characters.");
        }
        Map<String, Object> current = find(type, recordId, true);
        String payloadJson = json(payload);
        UUID lifecycleId;
        int version;
        String oldStatus;

        if (current == null) {
            try {
                lifecycleId = jdbc.queryForObject("""
                    INSERT INTO auralife.record_lifecycles(
                        record_type,record_id,status,version,payload,created_by)
                    VALUES (?, ?, 'DRAFT', 1, ?::jsonb, ?)
                    RETURNING id
                    """, UUID.class, type, recordId, payloadJson, actorId);
            } catch (DuplicateKeyException ex) {
                throw conflict("LIFECYCLE_CREATION_CONFLICT",
                    "This record lifecycle was created by another request.");
            }
            version = 1;
            oldStatus = null;
        } else {
            oldStatus = (String) current.get("status");
            if (!"DRAFT".equals(oldStatus)) {
                throw conflict("RECORD_NOT_DRAFT", "Only a draft record can be edited.");
            }
            lifecycleId = (UUID) current.get("id");
            version = ((Number) current.get("version")).intValue() + 1;
            jdbc.update("""
                UPDATE auralife.record_lifecycles
                SET payload=?::jsonb,version=?,updated_at=now()
                WHERE id=? AND status='DRAFT'
                """, payloadJson, version, lifecycleId);
        }
        jdbc.update("""
            INSERT INTO auralife.record_lifecycle_versions(
                lifecycle_id,version,payload,captured_by,reason)
            VALUES (?, ?, ?::jsonb, ?, ?)
            """, lifecycleId, version, payloadJson, actorId, reason);
        if (current == null) {
            history(lifecycleId, type, recordId, null, "DRAFT", actorId, reason);
        } else {
            history(lifecycleId, type, recordId, "DRAFT", "DRAFT", actorId, reason);
        }
        audit.record(actorId, current == null ? "RECORD_DRAFT_CREATED" : "RECORD_DRAFT_SAVED",
            type, recordId, statusValue(oldStatus), Map.of("status", "DRAFT", "version", version),
            reason, "SUCCESS", null, null, null);
        return detail(type, recordId);
    }

    @Transactional
    public Map<String, Object> submit(String recordType, UUID recordId, UUID actorId,
        Map<String, Object> payload, String comments) {
        if (comments != null && comments.length() > 10000) {
            throw bad("APPROVAL_COMMENTS_TOO_LONG", "Approval comments cannot exceed 10000 characters.");
        }
        String type = normalizeType(recordType);
        Map<String, Object> current = find(type, recordId, true);
        if (current == null) {
            saveDraft(type, recordId, actorId, payload, "Created on submission.");
        } else if (!"DRAFT".equals(current.get("status"))) {
            throw conflict("RECORD_NOT_DRAFT", "Only a draft record can be submitted.");
        } else if (payload != null) {
            saveDraft(type, recordId, actorId, payload, "Updated before submission.");
        }
        return transition(type, recordId, actorId, "DRAFT", "SUBMITTED", comments);
    }

    @Transactional
    public Map<String, Object> returnForCorrection(String recordType, UUID recordId,
        UUID actorId, String reason) {
        return returnForCorrection(recordType, recordId, actorId, reason, reason);
    }

    @Transactional
    public Map<String, Object> returnForCorrection(String recordType, UUID recordId,
        UUID actorId, String reason, String comments) {
        if (reason == null || reason.isBlank()) {
            throw bad("RETURN_REASON_REQUIRED", "A reason is required when returning a record for correction.");
        }
        if (reason.trim().length() > 1000) {
            throw bad("RETURN_REASON_TOO_LONG", "Return reasons cannot exceed 1000 characters.");
        }
        if (comments != null && comments.length() > 10000) {
            throw bad("APPROVAL_COMMENTS_TOO_LONG", "Approval comments cannot exceed 10000 characters.");
        }
        return transition(normalizeType(recordType), recordId, actorId, "SUBMITTED",
            "DRAFT", reason.trim(), comments);
    }

    @Transactional
    public Map<String, Object> lock(String recordType, UUID recordId, UUID actorId,
        String comments) {
        if (comments != null && comments.length() > 10000) {
            throw bad("APPROVAL_COMMENTS_TOO_LONG", "Approval comments cannot exceed 10000 characters.");
        }
        return transition(normalizeType(recordType), recordId, actorId, "SUBMITTED",
            "LOCKED", comments);
    }

    @Transactional
    public Map<String, Object> createFinalized(String recordType, UUID recordId, UUID actorId,
        Map<String, Object> payload, String comments) {
        if (comments != null && comments.length() > 10000) {
            throw bad("APPROVAL_COMMENTS_TOO_LONG", "Approval comments cannot exceed 10000 characters.");
        }
        saveDraft(recordType, recordId, actorId, payload, "Record finalized on creation.");
        String type = normalizeType(recordType);
        transition(type, recordId, actorId, "DRAFT", "SUBMITTED", comments);
        return transition(type, recordId, actorId, "SUBMITTED", "LOCKED", comments);
    }

    @Transactional
    public Map<String, Object> detail(String recordType, UUID recordId) {
        String type = normalizeType(recordType);
        Map<String, Object> lifecycle = find(type, recordId, false);
        if (lifecycle == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "LIFECYCLE_NOT_FOUND",
                "No lifecycle record exists for this entity.");
        }
        lifecycle.put("history", jdbc.query("""
            SELECT h.id,h.old_status,h.new_status,h.action_by,u.email AS actor_email,
                   h.reason,h.comments,h.created_at
            FROM auralife.record_lifecycle_history h
            JOIN auralife.users u ON u.id=h.action_by
            WHERE h.record_type=? AND h.related_entity_id=?
            ORDER BY h.created_at,h.id
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("oldStatus", rs.getString("old_status"));
                item.put("newStatus", rs.getString("new_status"));
                item.put("actionBy", rs.getObject("action_by", UUID.class));
                item.put("actor", rs.getString("actor_email"));
                item.put("reason", rs.getString("reason"));
                item.put("comments", rs.getString("comments"));
                item.put("timestamp", rs.getObject("created_at"));
                return item;
            }, type, recordId));
        lifecycle.put("versions", jdbc.query("""
            SELECT version,captured_by,u.email AS actor,captured_at,reason,payload
            FROM auralife.record_lifecycle_versions v
            JOIN auralife.users u ON u.id=v.captured_by
            WHERE lifecycle_id=? ORDER BY version
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("version", rs.getInt("version"));
                item.put("capturedBy", rs.getObject("captured_by", UUID.class));
                item.put("actor", rs.getString("actor"));
                item.put("capturedAt", rs.getObject("captured_at"));
                item.put("reason", rs.getString("reason"));
                item.put("payload", parseJson(rs.getString("payload")));
                return item;
            }, lifecycle.get("id")));
        return lifecycle;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detailIfExists(String recordType, UUID recordId) {
        String type = normalizeType(recordType);
        return find(type, recordId, false) == null ? null : detail(type, recordId);
    }

    @Transactional
    private Map<String, Object> transition(String recordType, UUID recordId, UUID actorId,
        String expectedStatus, String newStatus, String comments) {
        return transition(recordType, recordId, actorId, expectedStatus, newStatus,
            comments, comments);
    }

    private Map<String, Object> transition(String recordType, UUID recordId, UUID actorId,
        String expectedStatus, String newStatus, String reason, String comments) {
        Map<String, Object> current = find(recordType, recordId, true);
        if (current == null || !expectedStatus.equals(current.get("status"))) {
            throw conflict("LIFECYCLE_TRANSITION_INVALID",
                "The requested record lifecycle transition is not permitted.");
        }
        UUID lifecycleId = (UUID) current.get("id");
        int updated;
        if ("SUBMITTED".equals(newStatus)) {
            updated = jdbc.update("""
                UPDATE auralife.record_lifecycles
                SET status='SUBMITTED',submitted_by=?,submitted_at=now(),
                    return_reason=NULL,approval_comments=?,updated_at=now()
                WHERE id=? AND status='DRAFT'
                """, actorId, comments, lifecycleId);
        } else if ("DRAFT".equals(newStatus)) {
            updated = jdbc.update("""
                UPDATE auralife.record_lifecycles
                SET status='DRAFT',reviewed_by=?,reviewed_at=now(),
                    return_reason=?,approval_comments=?,updated_at=now()
                WHERE id=? AND status='SUBMITTED'
                """, actorId, reason, comments, lifecycleId);
        } else {
            updated = jdbc.update("""
                UPDATE auralife.record_lifecycles
                SET status='LOCKED',reviewed_by=?,reviewed_at=now(),
                    locked_by=?,locked_at=now(),approval_comments=?,updated_at=now()
                WHERE id=? AND status='SUBMITTED'
                """, actorId, actorId, comments, lifecycleId);
        }
        if (updated != 1) {
            throw conflict("LIFECYCLE_TRANSITION_CONFLICT",
                "The record lifecycle changed while this action was being processed.");
        }
        history(lifecycleId, recordType, recordId, expectedStatus, newStatus, actorId,
            "DRAFT".equals(newStatus) ? reason : null, comments);
        Map<String, Object> auditValue = new LinkedHashMap<>();
        auditValue.put("status", newStatus);
        auditValue.put("relatedEntityId", recordId);
        if (reason != null && !reason.isBlank()) auditValue.put("reason", reason);
        if (comments != null && !comments.isBlank()) auditValue.put("comments", comments);
        audit.record(actorId, "RECORD_" + newStatus, recordType, recordId,
            Map.of("status", expectedStatus),
            auditValue,
            comments, "SUCCESS", null, null, null);
        return detail(recordType, recordId);
    }

    private Map<String, Object> find(String recordType, UUID recordId, boolean forUpdate) {
        String sql = """
            SELECT l.*,c.email AS created_by_email,s.email AS submitted_by_email,
                   r.email AS reviewed_by_email,k.email AS locked_by_email
            FROM auralife.record_lifecycles l
            LEFT JOIN auralife.users c ON c.id=l.created_by
            LEFT JOIN auralife.users s ON s.id=l.submitted_by
            LEFT JOIN auralife.users r ON r.id=l.reviewed_by
            LEFT JOIN auralife.users k ON k.id=l.locked_by
            WHERE l.record_type=? AND l.record_id=?
            """ + (forUpdate ? " FOR UPDATE OF l" : "");
        return jdbc.query(sql, rs -> {
            if (!rs.next()) return null;
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("id", rs.getObject("id", UUID.class));
            result.put("recordType", rs.getString("record_type"));
            result.put("recordId", rs.getObject("record_id", UUID.class));
            result.put("status", rs.getString("status"));
            result.put("version", rs.getInt("version"));
            result.put("payload", parseJson(rs.getString("payload")));
            result.put("createdBy", rs.getObject("created_by", UUID.class));
            result.put("createdByEmail", rs.getString("created_by_email"));
            result.put("createdAt", rs.getObject("created_at"));
            result.put("submittedBy", rs.getObject("submitted_by", UUID.class));
            result.put("submittedByEmail", rs.getString("submitted_by_email"));
            result.put("submittedAt", rs.getObject("submitted_at"));
            result.put("reviewedBy", rs.getObject("reviewed_by", UUID.class));
            result.put("reviewedByEmail", rs.getString("reviewed_by_email"));
            result.put("reviewedAt", rs.getObject("reviewed_at"));
            result.put("lockedBy", rs.getObject("locked_by", UUID.class));
            result.put("lockedByEmail", rs.getString("locked_by_email"));
            result.put("lockedAt", rs.getObject("locked_at"));
            result.put("returnReason", rs.getString("return_reason"));
            result.put("approvalComments", rs.getString("approval_comments"));
            result.put("updatedAt", rs.getObject("updated_at"));
            return result;
        }, recordType, recordId);
    }

    private void history(UUID lifecycleId, String recordType, UUID recordId,
        String oldStatus, String newStatus, UUID actorId, String comments) {
        history(lifecycleId, recordType, recordId, oldStatus, newStatus, actorId, null, comments);
    }

    private void history(UUID lifecycleId, String recordType, UUID recordId,
        String oldStatus, String newStatus, UUID actorId, String reason, String comments) {
        jdbc.update("""
            INSERT INTO auralife.record_lifecycle_history(
                lifecycle_id,record_type,related_entity_id,old_status,new_status,
                action_by,reason,comments)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """, lifecycleId, recordType, recordId, oldStatus, newStatus, actorId,
                reason, comments);
    }

    private String normalizeType(String recordType) {
        String normalized = recordType == null ? "" : recordType.trim().toUpperCase();
        if (!RECORD_TYPES.contains(normalized)) {
            throw bad("LIFECYCLE_RECORD_TYPE_INVALID", "This record type does not use the lifecycle workflow.");
        }
        return normalized;
    }

    private String json(Map<String, Object> payload) {
        try {
            return mapper.writeValueAsString(payload == null ? Map.of() : payload);
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("Lifecycle payload is not serializable.", ex);
        }
    }

    private Object parseJson(String value) {
        try {
            return mapper.readValue(value, Object.class);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Stored lifecycle payload is invalid JSON.", ex);
        }
    }

    private Map<String, Object> statusValue(String status) {
        return status == null ? Map.of() : Map.of("status", status);
    }

    private ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    private ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
