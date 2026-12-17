package com.auralife.api.service;

import com.auralife.api.dto.ApprovalDecisionRequest;
import com.auralife.api.dto.ApprovalPolicyRequest;
import com.auralife.api.dto.ApprovalReassignRequest;
import com.auralife.api.dto.ApprovalSubmitRequest;
import com.auralife.api.exception.ApiException;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class ApprovalWorkflowService {
    private static final List<String> ACTIVE_STATUSES = List.of(
        "SUBMITTED_FOR_REVIEW", "UNDER_REVIEW", "CHANGES_REQUESTED", "RESUBMITTED");

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final AuditTrailService audit;
    private final NotificationService notifications;
    private final RecordLifecycleService lifecycle;
    private final HealerAvailabilityChangeService healerAvailabilityChanges;

    public ApprovalWorkflowService(JdbcTemplate jdbc, ObjectMapper mapper,
        AuditTrailService audit, NotificationService notifications,
        RecordLifecycleService lifecycle,
        HealerAvailabilityChangeService healerAvailabilityChanges) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.audit = audit;
        this.notifications = notifications;
        this.lifecycle = lifecycle;
        this.healerAvailabilityChanges = healerAvailabilityChanges;
    }

    @Transactional
    public Map<String, Object> submit(ApprovalSubmitRequest request, UUID actorId) {
        if (request.recordId() == null) {
            throw bad("RECORD_ID_REQUIRED", "A record ID is required.");
        }
        return submitInternal(request, actorId, null, "SUBMITTED_FOR_REVIEW", "SUBMITTED", null);
    }

    @Transactional
    public Map<String, Object> saveDraft(ApprovalSubmitRequest request, UUID actorId) {
        if (request.recordId() == null) {
            throw bad("RECORD_ID_REQUIRED", "A record ID is required.");
        }
        validateSubmissionContext(request, actorId);
        String recordType = normalize(request.recordType());
        String action = normalize(request.action());
        Map<String, Object> policy = jdbc.queryForMap("""
            SELECT id FROM auralife.approval_policies
            WHERE record_type=? AND action=? AND active=true
            """, recordType, action);
        List<Map<String, Object>> drafts = jdbc.queryForList("""
            SELECT id,submitted_by,status,version FROM auralife.approval_submissions
            WHERE record_type=? AND action=? AND record_id=?
              AND status IN ('DRAFT','CHANGES_REQUESTED')
            ORDER BY version DESC LIMIT 1 FOR UPDATE
            """, recordType, action, request.recordId());
        if (!drafts.isEmpty()) {
            Map<String, Object> draft = drafts.get(0);
            UUID owner = (UUID) draft.get("submitted_by");
            if (!owner.equals(actorId) && !hasRole(actorId, "ADMIN")) {
                throw forbidden("SUBMISSION_NOT_OWNED",
                    "Only the submitter or an administrator can edit this draft.");
            }
            int version = ((Number) draft.get("version")).intValue();
            jdbc.update("""
                UPDATE auralife.approval_submissions
                SET payload=?::jsonb,priority=?,updated_at=now()
                WHERE id=? AND status IN ('DRAFT','CHANGES_REQUESTED')
                """, json(request.payload()), request.priority() == null ? "NORMAL" : request.priority(),
                draft.get("id"));
            if (lifecycle.appliesTo(recordType)) {
                lifecycle.saveDraft(recordType, request.recordId(), actorId,
                    request.payload(), "Draft updated.");
            }
            history((UUID) draft.get("id"), actorId, "DRAFT_UPDATED",
                (String) draft.get("status"), (String) draft.get("status"), version,
                null, null, null);
            updateDraftRecordLink(recordType, request.recordId(), (UUID) draft.get("id"),
                version);
            return detailInternal((UUID) draft.get("id"));
        }
        if (jdbc.queryForObject("""
            SELECT count(*) FROM auralife.approval_submissions
            WHERE record_type=? AND action=? AND record_id=? AND status IN
                ('SUBMITTED_FOR_REVIEW','UNDER_REVIEW','RESUBMITTED')
            """, Integer.class, recordType, action, request.recordId()) > 0) {
            throw conflict("ACTIVE_SUBMISSION_EXISTS", "An active submission already exists for this record.");
        }
        int version = jdbc.queryForObject("""
            SELECT COALESCE(max(version),0)+1 FROM auralife.approval_submissions
            WHERE record_type=? AND action=? AND record_id=?
            """, Integer.class, recordType, action, request.recordId());
        UUID submissionId = jdbc.queryForObject("""
            INSERT INTO auralife.approval_submissions(policy_id,record_type,action,record_id,
                customer_id,case_episode_id,therapy_session_id,submitted_by,version,status,
                priority,payload,original_payload,submitted_at,due_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?::jsonb, ?::jsonb, NULL, NULL)
            RETURNING id
            """, UUID.class, policy.get("id"), recordType, action, request.recordId(),
            request.customerId(), request.caseEpisodeId(), request.therapySessionId(), actorId,
            version, request.priority() == null ? "NORMAL" : request.priority(),
            json(request.payload()), json(request.originalPayload()));
        if (lifecycle.appliesTo(recordType)) {
            lifecycle.saveDraft(recordType, request.recordId(), actorId,
                request.payload(), "Draft created.");
        }
        updateDraftRecordLink(recordType, request.recordId(), submissionId, version);
        history(submissionId, actorId, "DRAFT_CREATED", null, "DRAFT", version,
            null, null, null);
        audit.record(actorId, "APPROVAL_DRAFT_CREATED", "APPROVAL_SUBMISSION", submissionId,
            Map.of(), Map.of("recordType", recordType, "action", action, "version", version),
            null, "SUCCESS", null, null, null);
        return detailInternal(submissionId);
    }

    @Transactional
    public Map<String, Object> submitDraft(UUID submissionId, UUID actorId) {
        Map<String, Object> submission = lockSubmission(submissionId);
        String oldStatus = (String) submission.get("status");
        if (!List.of("DRAFT", "CHANGES_REQUESTED").contains(oldStatus)) {
            throw conflict("DRAFT_SUBMISSION_REQUIRED", "Only a draft submission can be submitted.");
        }
        UUID submittedBy = (UUID) submission.get("submitted_by");
        if (!submittedBy.equals(actorId) && !hasRole(actorId, "ADMIN")) {
            throw forbidden("SUBMISSION_NOT_OWNED", "Only the submitter or an administrator can submit this draft.");
        }
        OffsetDateTime dueAt = OffsetDateTime.now(IndiaTime.ZONE)
            .plusHours(((Number) submission.get("due_hours")).longValue());
        jdbc.update("""
            UPDATE auralife.approval_assignments SET unassigned_at=now()
            WHERE submission_id=? AND unassigned_at IS NULL
            """, submissionId);
        jdbc.update("""
            UPDATE auralife.approval_levels SET status='SKIPPED',updated_at=now()
            WHERE submission_id=? AND status IN ('PENDING','UNDER_REVIEW','CHANGES_REQUESTED')
            """, submissionId);
        createLevels(submissionId, (UUID) submission.get("policy_id"), actorId,
            (Boolean) submission.get("allow_self_approval"));
        jdbc.update("""
            UPDATE auralife.approval_submissions SET status='SUBMITTED_FOR_REVIEW',
                submitted_at=now(),due_at=?,current_assigned_reviewer=(
                    SELECT reviewer_id FROM auralife.approval_levels
                    WHERE submission_id=? AND level_number=1 AND reviewer_id IS NOT NULL
                      AND status='PENDING'
                    ORDER BY created_at LIMIT 1),updated_at=now()
                ,current_level=1
            WHERE id=? AND status=?
            """, dueAt, submissionId, submissionId, oldStatus);
        if (lifecycle.appliesTo((String) submission.get("record_type"))) {
            lifecycle.submit((String) submission.get("record_type"),
                (UUID) submission.get("record_id"), actorId,
                jsonMap(submission.get("payload")), null);
        }
        int version = ((Number) submission.get("version")).intValue();
        if ("SESSION_REPORT".equals(submission.get("record_type"))) {
            jdbc.update("""
                UPDATE auralife.session_reports SET approval_status='PENDING_REVIEW',
                    approval_submission_id=?,approval_version=?,submitted_by=?,submitted_at=now(),
                    updated_at=now() WHERE therapy_session_id=?
                """, submissionId, version, actorId, submission.get("record_id"));
        } else {
            updateRecordStatus((String) submission.get("record_type"),
                (UUID) submission.get("record_id"), "PENDING_REVIEW");
        }
        String historyAction = "CHANGES_REQUESTED".equals(oldStatus) ? "RESUBMITTED" : "SUBMITTED";
        history(submissionId, actorId, historyAction, oldStatus, "SUBMITTED_FOR_REVIEW",
            version, null, null, null);
        notifyAssignedReviewers(submissionId, "New review submitted",
            "A new record is awaiting review.", "approval-submitted:" + submissionId);
        notifyAdmins("New review submitted",
            "A new record is awaiting review.", "approval-admin-submitted:" + submissionId);
        audit.record(actorId, "APPROVAL_SUBMITTED", "APPROVAL_SUBMISSION", submissionId,
            Map.of("status", "DRAFT"),
            Map.of("status", "SUBMITTED_FOR_REVIEW", "version", version),
            null, "SUCCESS", null, null, null);
        return detailInternal(submissionId);
    }

    @Transactional
    public Map<String, Object> submitSessionReport(UUID sessionId, UUID actorId,
        Map<String, Object> payload, Map<String, Object> originalPayload) {
        Map<String, Object> context = jdbc.queryForMap("""
            SELECT a.customer_id,a.case_episode_id,ts.id AS therapy_session_id
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            WHERE ts.id=?
            """, sessionId);
        ApprovalSubmitRequest request = new ApprovalSubmitRequest(
            "SESSION_REPORT", "SUBMIT_FOR_REVIEW", sessionId,
            (UUID) context.get("customer_id"), (UUID) context.get("case_episode_id"),
            (UUID) context.get("therapy_session_id"), "NORMAL", payload, originalPayload);
        return submit(request, actorId);
    }

    @Transactional
    public Map<String, Object> resubmit(UUID submissionId, UUID actorId,
        Map<String, Object> payload) {
        Map<String, Object> previous = jdbc.queryForMap("""
            SELECT id,submitted_by,status,record_type,action,record_id,customer_id,
                   case_episode_id,therapy_session_id,original_payload,version
            FROM auralife.approval_submissions WHERE id=? FOR UPDATE
            """, submissionId);
        String status = (String) previous.get("status");
        if (!List.of("CHANGES_REQUESTED", "REJECTED").contains(status)) {
            throw conflict("RESUBMISSION_NOT_ALLOWED", "Only a changes-requested or rejected submission can be resubmitted.");
        }
        UUID submittedBy = (UUID) previous.get("submitted_by");
        if (!submittedBy.equals(actorId) && !hasRole(actorId, "ADMIN")) {
            throw forbidden("SUBMISSION_NOT_OWNED", "Only the submitter or an administrator can resubmit.");
        }
        jdbc.update("""
            UPDATE auralife.approval_submissions SET status='SUPERSEDED',updated_at=now()
            WHERE id=? AND status=?
            """, submissionId, status);
        history(submissionId, actorId, "SUPERSEDED", status, "SUPERSEDED",
            ((Number) previous.get("version")).intValue(), null, null, "Superseded by a new submission.");
        ApprovalSubmitRequest request = new ApprovalSubmitRequest(
            (String) previous.get("record_type"), (String) previous.get("action"),
            (UUID) previous.get("record_id"), (UUID) previous.get("customer_id"),
            (UUID) previous.get("case_episode_id"), (UUID) previous.get("therapy_session_id"),
            "NORMAL", payload, jsonMap(previous.get("original_payload")));
        Map<String, Object> result = submitInternal(request, actorId, null,
            "RESUBMITTED", "RESUBMITTED", submissionId);
        UUID replacementId = (UUID) result.get("id");
        jdbc.update("""
            UPDATE auralife.approval_submissions SET superseded_by_submission_id=?,updated_at=now()
            WHERE id=? AND status='SUPERSEDED'
            """, replacementId, submissionId);
        return result;
    }

    @Transactional
    public Map<String, Object> startReview(UUID submissionId, UUID actorId) {
        Map<String, Object> submission = lockSubmission(submissionId);
        if (!ACTIVE_STATUSES.contains(submission.get("status"))) {
            throw conflict("SUBMISSION_NOT_ACTIVE", "This submission is no longer active.");
        }
        Map<String, Object> level = currentLevelForReviewer(submission, actorId);
        String levelStatus = (String) level.get("status");
        if (!List.of("PENDING", "UNDER_REVIEW").contains(levelStatus)) {
            throw conflict("REVIEW_ALREADY_DECIDED", "This review has already been decided.");
        }
        if ("PENDING".equals(levelStatus)) {
            jdbc.update("""
                UPDATE auralife.approval_levels SET status='UNDER_REVIEW',review_started_at=now(),updated_at=now()
                WHERE id=? AND status='PENDING'
                """, level.get("id"));
            jdbc.update("""
                UPDATE auralife.approval_submissions SET status='UNDER_REVIEW',updated_at=now()
                WHERE id=? AND status IN ('SUBMITTED_FOR_REVIEW','RESUBMITTED')
                """, submissionId);
            history(submissionId, actorId, "STARTED_REVIEW", (String) submission.get("status"),
                "UNDER_REVIEW", ((Number) submission.get("version")).intValue(), null, null, null);
            audit.record(actorId, "APPROVAL_REVIEW_STARTED", "APPROVAL_SUBMISSION", submissionId,
                Map.of("status", submission.get("status")), Map.of("status", "UNDER_REVIEW"),
                null, "SUCCESS", null, null, null);
        }
        return detailInternal(submissionId);
    }

    @Transactional
    public Map<String, Object> decide(UUID submissionId, UUID actorId,
        ApprovalDecisionRequest request) {
        Map<String, Object> submission = lockSubmission(submissionId);
        if (!ACTIVE_STATUSES.contains(submission.get("status"))) {
            throw conflict("SUBMISSION_NOT_ACTIVE", "This submission is no longer active.");
        }
        Map<String, Object> level = currentLevelForReviewer(submission, actorId);
        if (!List.of("PENDING", "UNDER_REVIEW").contains(level.get("status"))) {
            throw conflict("REVIEW_ALREADY_DECIDED", "This review has already been decided.");
        }
        String decision = request.decision();
        if ("REQUEST_CHANGES".equals(decision) && !StringUtils.hasText(request.comments())) {
            throw bad("CHANGE_REASON_REQUIRED", "Reviewer comments explaining the requested changes are required.");
        }
        if ("REJECT".equals(decision) && !StringUtils.hasText(request.reason())) {
            throw bad("REJECTION_REASON_REQUIRED", "A rejection reason is required.");
        }
        String oldStatus = (String) submission.get("status");
        if ("APPROVE".equals(decision)) {
            approveLevel(submission, level, actorId, request);
        } else if ("REQUEST_CHANGES".equals(decision)) {
            requestChanges(submission, level, actorId, request);
        } else {
            reject(submission, level, actorId, request);
        }
        Map<String, Object> updated = jdbc.queryForMap(
            "SELECT status FROM auralife.approval_submissions WHERE id=?", submissionId);
        audit.record(actorId, "APPROVAL_" + decision, "APPROVAL_SUBMISSION", submissionId,
            Map.of("status", oldStatus), Map.of("status", updated.get("status")),
            request.reason(), "SUCCESS", null, null, null);
        return detailInternal(submissionId);
    }

    @Transactional
    public Map<String, Object> reassign(UUID submissionId, UUID actorId,
        ApprovalReassignRequest request) {
        Map<String, Object> submission = lockSubmission(submissionId);
        if (!ACTIVE_STATUSES.contains(submission.get("status"))) {
            throw conflict("SUBMISSION_NOT_ACTIVE", "This submission is no longer active.");
        }
        if (!hasRole(actorId, "ADMIN") && !hasRole(actorId, "LEAD_PRACTITIONER")) {
            throw forbidden("REASSIGNMENT_NOT_ALLOWED", "Only an administrator or lead practitioner can reassign.");
        }
        int currentLevel = ((Number) submission.get("current_level")).intValue();
        Map<String, Object> level = jdbc.queryForList("""
            SELECT id,reviewer_id,status FROM auralife.approval_levels
            WHERE submission_id=? AND level_number=? AND reviewer_id IS NOT NULL
            ORDER BY created_at LIMIT 1
            """, submissionId, currentLevel).stream().findFirst()
            .orElseThrow(() -> bad("ASSIGNMENT_NOT_FOUND", "No reviewer is assigned to the current level."));
        UUID currentReviewer = (UUID) level.get("reviewer_id");
        if (currentReviewer.equals(request.reviewerId())) {
            throw conflict("REVIEWER_UNCHANGED", "Choose a different reviewer.");
        }
        Map<String, Object> policyLevel = policyLevel((UUID) submission.get("policy_id"), currentLevel);
        if (!hasRole(request.reviewerId(), (String) policyLevel.get("required_role"))) {
            throw bad("REVIEWER_NOT_ELIGIBLE", "The selected user does not have the required reviewer role.");
        }
        jdbc.update("""
            UPDATE auralife.approval_assignments SET unassigned_at=now()
            WHERE submission_id=? AND reviewer_id=? AND unassigned_at IS NULL
            """, submissionId, currentReviewer);
        jdbc.update("""
            UPDATE auralife.approval_levels SET reviewer_id=?,updated_at=now()
            WHERE id=? AND status IN ('PENDING','UNDER_REVIEW')
            """, request.reviewerId(), level.get("id"));
        jdbc.update("""
            INSERT INTO auralife.approval_assignments(submission_id,reviewer_id,assigned_by,reason)
            VALUES (?, ?, ?, ?)
            """, submissionId, request.reviewerId(), actorId, request.reason());
        jdbc.update("""
            UPDATE auralife.approval_submissions SET current_assigned_reviewer=?,updated_at=now()
            WHERE id=?
            """, request.reviewerId(), submissionId);
        history(submissionId, actorId, "REASSIGNED", (String) submission.get("status"),
            (String) submission.get("status"), ((Number) submission.get("version")).intValue(),
            null, null, request.reason());
        notify(request.reviewerId(), "Review reassigned",
            "A review has been reassigned to you.", "approval-reassigned:" + submissionId);
        audit.record(actorId, "APPROVAL_REASSIGNED", "APPROVAL_SUBMISSION", submissionId,
            Map.of("reviewerId", currentReviewer), Map.of("reviewerId", request.reviewerId()),
            request.reason(), "SUCCESS", null, null, null);
        return detailInternal(submissionId);
    }

    @Transactional
    public Map<String, Object> withdraw(UUID submissionId, UUID actorId) {
        Map<String, Object> submission = lockSubmission(submissionId);
        if (!ACTIVE_STATUSES.contains(submission.get("status"))
            && !"DRAFT".equals(submission.get("status"))) {
            throw conflict("SUBMISSION_NOT_ACTIVE", "This submission is no longer active.");
        }
        UUID submittedBy = (UUID) submission.get("submitted_by");
        if (!submittedBy.equals(actorId) && !hasRole(actorId, "ADMIN")) {
            throw forbidden("SUBMISSION_NOT_OWNED", "Only the submitter or an administrator can withdraw.");
        }
        String oldStatus = (String) submission.get("status");
        jdbc.update("""
            UPDATE auralife.approval_submissions SET status='WITHDRAWN',withdrawn_at=now(),updated_at=now()
            WHERE id=? AND status=?
            """, submissionId, oldStatus);
        updateRecordStatus((String) submission.get("record_type"),
            (UUID) submission.get("record_id"), "WITHDRAWN");
        history(submissionId, actorId, "WITHDRAWN", oldStatus, "WITHDRAWN",
            ((Number) submission.get("version")).intValue(), null, null, null);
        audit.record(actorId, "APPROVAL_WITHDRAWN", "APPROVAL_SUBMISSION", submissionId,
            Map.of("status", oldStatus), Map.of("status", "WITHDRAWN"), null,
            "SUCCESS", null, null, null);
        return detailInternal(submissionId);
    }

    @Transactional
    public Map<String, Object> cancel(UUID submissionId, UUID actorId) {
        Map<String, Object> submission = lockSubmission(submissionId);
        if (!ACTIVE_STATUSES.contains(submission.get("status"))
            && !"DRAFT".equals(submission.get("status"))) {
            throw conflict("SUBMISSION_NOT_ACTIVE", "This submission is no longer active.");
        }
        if (!hasRole(actorId, "ADMIN")) {
            throw forbidden("CANCEL_NOT_ALLOWED", "Only an administrator can cancel a submission.");
        }
        String oldStatus = (String) submission.get("status");
        jdbc.update("""
            UPDATE auralife.approval_submissions SET status='CANCELLED',updated_at=now()
            WHERE id=? AND status=?
            """, submissionId, oldStatus);
        updateRecordStatus((String) submission.get("record_type"),
            (UUID) submission.get("record_id"), "CANCELLED");
        history(submissionId, actorId, "CANCELLED", oldStatus, "CANCELLED",
            ((Number) submission.get("version")).intValue(), null, null, null);
        audit.record(actorId, "APPROVAL_CANCELLED", "APPROVAL_SUBMISSION", submissionId,
            Map.of("status", oldStatus), Map.of("status", "CANCELLED"), null,
            "SUCCESS", null, null, null);
        return detailInternal(submissionId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> queue(UUID actorId, String status, String recordType,
        UUID customerId, UUID caseId, UUID submittedBy, UUID assignedReviewer,
        String priority, LocalDate from, LocalDate to, String search, int page,
        int size, String sort, String direction) {
        return queueInternal(actorId, status, recordType, customerId, caseId, submittedBy,
            assignedReviewer, priority, from, to, search, page, size, sort, direction, false);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> healerQueue(UUID actorId, String status, String recordType,
        String priority, LocalDate from, LocalDate to, String search, int page,
        int size, String sort, String direction) {
        return queueInternal(actorId, status, recordType, null, null, actorId, null,
            priority, from, to, search, page, size, sort, direction, true);
    }

    private Map<String, Object> queueInternal(UUID actorId, String status, String recordType,
        UUID customerId, UUID caseId, UUID submittedBy, UUID assignedReviewer,
        String priority, LocalDate from, LocalDate to, String search, int page,
        int size, String sort, String direction, boolean healerOnly) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(status)) {
            where.append(" AND s.status=? "); args.add(status.trim().toUpperCase(Locale.ROOT));
        }
        if (StringUtils.hasText(recordType)) {
            where.append(" AND s.record_type=? "); args.add(recordType.trim().toUpperCase(Locale.ROOT));
        }
        if (customerId != null) {
            where.append(" AND s.customer_id=? "); args.add(customerId);
        }
        if (caseId != null) {
            where.append(" AND s.case_episode_id=? "); args.add(caseId);
        }
        if (submittedBy != null) {
            where.append(" AND s.submitted_by=? "); args.add(submittedBy);
        }
        if (assignedReviewer != null) {
            where.append(" AND s.current_assigned_reviewer=? "); args.add(assignedReviewer);
        }
        if (StringUtils.hasText(priority)) {
            where.append(" AND s.priority=? "); args.add(priority.trim().toUpperCase(Locale.ROOT));
        }
        if (from != null) {
            where.append(" AND s.submitted_at>=? ");
            args.add(from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime());
        }
        if (to != null) {
            where.append(" AND s.submitted_at<? ");
            args.add(to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime());
        }
        if (StringUtils.hasText(search)) {
            where.append("""
                AND (c.full_name ILIKE ? OR ce.case_ref ILIKE ? OR u.email ILIKE ?
                    OR cast(s.record_id AS text) ILIKE ?)
                """);
            String term = "%" + search.trim() + "%";
            args.add(term); args.add(term); args.add(term); args.add(term);
        }
        if (!healerOnly && !hasRole(actorId, "ADMIN") && !hasRole(actorId, "LEAD_PRACTITIONER")) {
            where.append("""
                AND EXISTS (
                    SELECT 1 FROM auralife.approval_levels al
                    WHERE al.submission_id=s.id AND al.level_number=s.current_level
                      AND al.reviewer_id=?
                )
                """);
            args.add(actorId);
        }
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(100, size));
        long total = jdbc.queryForObject(
            "SELECT count(*) FROM auralife.approval_submissions s "
                + "JOIN auralife.users u ON u.id=s.submitted_by "
                + "LEFT JOIN auralife.customers c ON c.id=s.customer_id "
                + "LEFT JOIN auralife.case_episodes ce ON ce.id=s.case_episode_id "
                + where,
            Long.class, new ArrayList<>(args).toArray());
        args.add(safeSize);
        args.add((long) safePage * safeSize);
        String orderBy = queueOrder(sort, direction);
        List<Map<String, Object>> items = jdbc.query("""
            SELECT s.id,s.record_type,s.action,s.record_id,s.customer_id,s.case_episode_id,
                   s.therapy_session_id,s.version,s.status,s.priority,s.current_level,
                   s.current_assigned_reviewer,s.submitted_at,s.due_at,s.updated_at,
                   rl.status AS lifecycle_status,
                   u.email AS submitted_by_email,rv.email AS assigned_reviewer_email,
                   c.full_name AS customer_name,ce.case_ref
            FROM auralife.approval_submissions s
            JOIN auralife.users u ON u.id=s.submitted_by
            LEFT JOIN auralife.users rv ON rv.id=s.current_assigned_reviewer
            LEFT JOIN auralife.customers c ON c.id=s.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id=s.case_episode_id
            LEFT JOIN auralife.record_lifecycles rl
              ON rl.record_type=s.record_type AND rl.record_id=s.record_id
            """ + where + " ORDER BY " + orderBy + " LIMIT ? OFFSET ?",
            (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("recordType", rs.getString("record_type"));
                item.put("action", rs.getString("action"));
                item.put("recordId", rs.getObject("record_id", UUID.class));
                item.put("customerId", rs.getObject("customer_id", UUID.class));
                item.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                item.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
                item.put("version", rs.getInt("version"));
                item.put("status", rs.getString("status"));
                item.put("lifecycleStatus", rs.getString("lifecycle_status"));
                item.put("priority", rs.getString("priority"));
                item.put("currentLevel", rs.getInt("current_level"));
                item.put("submittedBy", rs.getString("submitted_by_email"));
                item.put("assignedReviewer", rs.getString("assigned_reviewer_email"));
                item.put("customerName", rs.getString("customer_name"));
                item.put("caseReference", rs.getString("case_ref"));
                item.put("submittedAt", rs.getObject("submitted_at", OffsetDateTime.class));
                item.put("dueAt", rs.getObject("due_at", OffsetDateTime.class));
                item.put("lastUpdated", rs.getObject("updated_at", OffsetDateTime.class));
                return item;
            }, args.toArray());
        return Map.of(
            "summary", queueSummary(actorId, healerOnly),
            "items", items,
            "page", safePage,
            "size", safeSize,
            "totalElements", total,
            "totalPages", total == 0 ? 0 : (int) Math.ceil((double) total / safeSize));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(UUID actorId, UUID submissionId) {
        Map<String, Object> submission = jdbc.queryForMap(
            "SELECT * FROM auralife.approval_submissions WHERE id=?", submissionId);
        if (!canView(actorId, submission)) {
            throw forbidden("APPROVAL_VIEW_NOT_ALLOWED", "You cannot view this approval submission.");
        }
        return detailInternal(submissionId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detailInternal(UUID submissionId) {
        Map<String, Object> row = jdbc.queryForMap("""
            SELECT s.*,u.email AS submitted_by_email,rv.email AS assigned_reviewer_email,
                   c.full_name AS customer_name,ce.case_ref
            FROM auralife.approval_submissions s
            JOIN auralife.users u ON u.id=s.submitted_by
            LEFT JOIN auralife.users rv ON rv.id=s.current_assigned_reviewer
            LEFT JOIN auralife.customers c ON c.id=s.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id=s.case_episode_id
            WHERE s.id=?
            """, submissionId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", row.get("id"));
        result.put("recordType", row.get("record_type"));
        result.put("action", row.get("action"));
        result.put("recordId", row.get("record_id"));
        result.put("customerId", row.get("customer_id"));
        result.put("caseEpisodeId", row.get("case_episode_id"));
        result.put("therapySessionId", row.get("therapy_session_id"));
        result.put("submittedBy", row.get("submitted_by_email"));
        result.put("assignedReviewer", row.get("assigned_reviewer_email"));
        result.put("customerName", row.get("customer_name"));
        result.put("caseReference", row.get("case_ref"));
        result.put("version", row.get("version"));
        result.put("status", row.get("status"));
        result.put("lifecycleStatus", lifecycle.appliesTo((String) row.get("record_type"))
            ? lifecycle.detailIfExists((String) row.get("record_type"),
                (UUID) row.get("record_id")) == null ? null
                : lifecycle.detailIfExists((String) row.get("record_type"),
                    (UUID) row.get("record_id")).get("status")
            : null);
        result.put("priority", row.get("priority"));
        result.put("currentLevel", row.get("current_level"));
        result.put("submittedAt", row.get("submitted_at"));
        result.put("dueAt", row.get("due_at"));
        result.put("approvedAt", row.get("approved_at"));
        result.put("rejectedAt", row.get("rejected_at"));
        result.put("previousSubmissionId", row.get("previous_submission_id"));
        result.put("supersededBySubmissionId", row.get("superseded_by_submission_id"));
        result.put("payload", jsonMap(row.get("payload")));
        result.put("originalPayload", jsonMap(row.get("original_payload")));
        result.put("levels", jdbc.query("""
            SELECT al.id,al.level_number,al.reviewer_id,u.email AS reviewer_email,
                   al.status,al.comments,al.fields_requested,al.review_started_at,al.decided_at
            FROM auralife.approval_levels al
            LEFT JOIN auralife.users u ON u.id=al.reviewer_id
            WHERE al.submission_id=? ORDER BY al.level_number,al.created_at
            """, (rs, rowNumber) -> {
                Map<String, Object> level = new LinkedHashMap<>();
                level.put("id", rs.getObject("id", UUID.class));
                level.put("levelNumber", rs.getInt("level_number"));
                level.put("reviewerId", rs.getObject("reviewer_id", UUID.class));
                level.put("reviewer", rs.getString("reviewer_email"));
                level.put("status", rs.getString("status"));
                level.put("comments", rs.getString("comments"));
                level.put("fieldsRequested", jsonList(rs.getString("fields_requested")));
                level.put("reviewStartedAt", rs.getObject("review_started_at", OffsetDateTime.class));
                level.put("decidedAt", rs.getObject("decided_at", OffsetDateTime.class));
                return level;
            }, submissionId));
        result.put("history", jdbc.query("""
            SELECT h.id,h.actor_id,u.email AS actor_email,h.action,h.previous_status,h.new_status,
                   h.submission_version,h.comments,h.fields_requested,h.reason,h.created_at
            FROM auralife.approval_history h LEFT JOIN auralife.users u ON u.id=h.actor_id
            WHERE h.submission_id=? ORDER BY h.created_at,h.id
            """, (rs, rowNumber) -> {
                Map<String, Object> event = new LinkedHashMap<>();
                event.put("id", rs.getObject("id", UUID.class));
                event.put("actor", rs.getString("actor_email"));
                event.put("action", rs.getString("action"));
                event.put("previousStatus", rs.getString("previous_status"));
                event.put("newStatus", rs.getString("new_status"));
                event.put("version", rs.getInt("submission_version"));
                event.put("comments", rs.getString("comments"));
                event.put("fieldsRequested", jsonList(rs.getString("fields_requested")));
                event.put("reason", rs.getString("reason"));
                event.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                return event;
            }, submissionId));
        result.put("assignments", jdbc.query("""
            SELECT aa.id,aa.reviewer_id,u.email AS reviewer_email,aa.assigned_by,
                   aa.reason,aa.assigned_at,aa.unassigned_at
            FROM auralife.approval_assignments aa
            JOIN auralife.users u ON u.id=aa.reviewer_id
            WHERE aa.submission_id=? ORDER BY aa.assigned_at,aa.id
            """, (rs, rowNumber) -> {
                Map<String, Object> assignment = new LinkedHashMap<>();
                assignment.put("id", rs.getObject("id", UUID.class));
                assignment.put("reviewerId", rs.getObject("reviewer_id", UUID.class));
                assignment.put("reviewer", rs.getString("reviewer_email"));
                assignment.put("reason", rs.getString("reason"));
                assignment.put("assignedAt", rs.getObject("assigned_at", OffsetDateTime.class));
                assignment.put("unassignedAt", rs.getObject("unassigned_at", OffsetDateTime.class));
                return assignment;
            }, submissionId));
        result.put("versions", jdbc.query("""
            SELECT id,version,status,submitted_at,approved_at,
                   previous_submission_id,superseded_by_submission_id
            FROM auralife.approval_submissions
            WHERE record_type=? AND action=? AND record_id=?
            ORDER BY version
            """, (rs, rowNumber) -> {
                Map<String, Object> version = new LinkedHashMap<>();
                version.put("id", rs.getObject("id", UUID.class));
                version.put("version", rs.getInt("version"));
                version.put("status", rs.getString("status"));
                version.put("submittedAt", rs.getObject("submitted_at", OffsetDateTime.class));
                version.put("approvedAt", rs.getObject("approved_at", OffsetDateTime.class));
                version.put("previousSubmissionId",
                    rs.getObject("previous_submission_id", UUID.class));
                version.put("supersededBySubmissionId",
                    rs.getObject("superseded_by_submission_id", UUID.class));
                return version;
            }, row.get("record_type"), row.get("action"), row.get("record_id")));
        result.put("related", relatedContext((UUID) row.get("customer_id"),
            (UUID) row.get("case_episode_id"), (UUID) row.get("therapy_session_id")));
        if (lifecycle.appliesTo((String) row.get("record_type"))) {
            Map<String, Object> lifecycleDetail = lifecycle.detailIfExists(
                (String) row.get("record_type"), (UUID) row.get("record_id"));
            if (lifecycleDetail != null) result.put("lifecycle", lifecycleDetail);
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> policies() {
        return jdbc.query("""
            SELECT p.id,p.record_type,p.action,p.required_level_count,p.all_required,
                   p.due_hours,p.allow_self_approval,p.downstream_action,p.active,p.updated_at,
                   (SELECT jsonb_agg(jsonb_build_object(
                       'levelNumber',l.level_number,'requiredRole',l.required_role,
                       'requiredCount',l.required_count,'minimumApprovals',l.minimum_approvals,
                       'sequential',l.sequential) ORDER BY l.level_number)
                    FROM auralife.approval_policy_levels l WHERE l.policy_id=p.id) AS levels
            FROM auralife.approval_policies p ORDER BY p.record_type,p.action
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("recordType", rs.getString("record_type"));
                item.put("action", rs.getString("action"));
                item.put("requiredLevelCount", rs.getInt("required_level_count"));
                item.put("allRequired", rs.getBoolean("all_required"));
                item.put("dueHours", rs.getInt("due_hours"));
                item.put("allowSelfApproval", rs.getBoolean("allow_self_approval"));
                item.put("downstreamAction", rs.getString("downstream_action"));
                item.put("active", rs.getBoolean("active"));
                item.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
                item.put("levels", jsonList(rs.getString("levels")));
                return item;
            });
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> reviewers() {
        return jdbc.query("""
            SELECT u.id,u.email,string_agg(r.code, ',' ORDER BY r.code) AS roles
            FROM auralife.users u
            JOIN auralife.user_roles ur ON ur.user_id=u.id
            JOIN auralife.roles r ON r.id=ur.role_id
            WHERE u.status='ACTIVE' AND r.code IN ('REVIEWER','LEAD_PRACTITIONER','ADMIN')
            GROUP BY u.id,u.email ORDER BY u.email
            """, (rs, row) -> Map.of("id", rs.getObject("id", UUID.class),
                "email", rs.getString("email"), "roles", rs.getString("roles")));
    }

    @Transactional
    public Map<String, Object> upsertPolicy(String recordType, String action,
        ApprovalPolicyRequest request) {
        return upsertPolicy(recordType, action, request, null);
    }

    @Transactional
    public Map<String, Object> upsertPolicy(String recordType, String action,
        ApprovalPolicyRequest request, UUID actorId) {
        String normalizedType = normalize(recordType);
        String normalizedAction = normalize(action);
        if (request.levels() == null || request.levels().size() != request.requiredLevelCount()) {
            throw bad("POLICY_LEVEL_COUNT", "The number of policy levels must match requiredLevelCount.");
        }
        for (int i = 0; i < request.levels().size(); i++) {
            ApprovalPolicyRequest.ApprovalPolicyLevelRequest level = request.levels().get(i);
            String requiredRole = normalize(level.requiredRole());
            if (level.levelNumber() != i + 1 || level.minimumApprovals() > level.requiredCount()
                || !List.of("ADMIN", "LEAD_PRACTITIONER", "REVIEWER").contains(requiredRole)) {
                throw bad("POLICY_LEVEL_INVALID", "Policy levels must be sequential and minimum approvals cannot exceed required count.");
            }
        }
        UUID policyId = jdbc.queryForObject("""
            INSERT INTO auralife.approval_policies(record_type,action,required_level_count,
                all_required,due_hours,allow_self_approval,downstream_action,active,updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, true, now())
            ON CONFLICT (record_type,action) DO UPDATE SET
                required_level_count=EXCLUDED.required_level_count,
                all_required=EXCLUDED.all_required,due_hours=EXCLUDED.due_hours,
                allow_self_approval=EXCLUDED.allow_self_approval,
                downstream_action=EXCLUDED.downstream_action,active=true,updated_at=now()
            RETURNING id
            """, UUID.class, normalizedType, normalizedAction, request.requiredLevelCount(),
            request.allRequired(), request.dueHours(), request.allowSelfApproval(),
            request.downstreamAction());
        jdbc.update("DELETE FROM auralife.approval_policy_levels WHERE policy_id=?", policyId);
        for (ApprovalPolicyRequest.ApprovalPolicyLevelRequest level : request.levels()) {
            jdbc.update("""
                INSERT INTO auralife.approval_policy_levels(policy_id,level_number,required_role,
                    required_count,minimum_approvals,sequential)
                VALUES (?, ?, ?, ?, ?, ?)
                """, policyId, level.levelNumber(), normalize(level.requiredRole()),
                level.requiredCount(), level.minimumApprovals(), level.sequential());
        }
        Map<String, Object> saved = policies().stream()
            .filter(item -> normalizedType.equals(item.get("recordType"))
                && normalizedAction.equals(item.get("action")))
            .findFirst().orElseThrow();
        if (actorId != null) {
            audit.record(actorId, "APPROVAL_POLICY_UPDATED", "APPROVAL_POLICY", policyId,
                Map.of(), Map.of("recordType", normalizedType, "action", normalizedAction,
                    "requiredLevelCount", request.requiredLevelCount(),
                    "allowSelfApproval", request.allowSelfApproval()),
                null, "SUCCESS", null, null, null);
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> analytics() {
        Map<String, Object> totals = jdbc.queryForMap("""
            SELECT count(*) AS total_submissions,
              count(*) FILTER(WHERE status IN ('SUBMITTED_FOR_REVIEW','UNDER_REVIEW','CHANGES_REQUESTED','RESUBMITTED')) AS pending,
              count(*) FILTER(WHERE status='APPROVED') AS approved,
              count(*) FILTER(WHERE status='REJECTED') AS rejected,
              count(*) FILTER(WHERE status='CHANGES_REQUESTED') AS changes_requested,
              avg(EXTRACT(EPOCH FROM (approved_at-submitted_at))/3600)
                FILTER(WHERE status='APPROVED') AS average_turnaround_hours
            FROM auralife.approval_submissions
            """);
        totals.put("byRecordType", jdbc.query("""
            SELECT record_type,count(*) AS submissions,
              count(*) FILTER(WHERE status='APPROVED') AS approved,
              count(*) FILTER(WHERE status='REJECTED') AS rejected
            FROM auralife.approval_submissions GROUP BY record_type ORDER BY submissions DESC
            """, (rs, row) -> Map.of("recordType", rs.getString("record_type"),
                "submissions", rs.getLong("submissions"), "approved", rs.getLong("approved"),
                "rejected", rs.getLong("rejected"))));
        totals.put("reviewerWorkload", jdbc.query("""
            SELECT u.id AS reviewer_id,u.email,
              count(*) FILTER(WHERE al.status IN ('PENDING','UNDER_REVIEW')) AS pending,
              count(*) FILTER(WHERE al.status='APPROVED') AS approved
            FROM auralife.users u
            JOIN auralife.user_roles ur ON ur.user_id=u.id
            JOIN auralife.roles r ON r.id=ur.role_id
            LEFT JOIN auralife.approval_levels al ON al.reviewer_id=u.id
            WHERE r.code IN ('REVIEWER','LEAD_PRACTITIONER','ADMIN')
            GROUP BY u.id,u.email ORDER BY pending DESC,u.email
            """, (rs, row) -> Map.of("reviewerId", rs.getObject("reviewer_id", UUID.class),
                "reviewer", rs.getString("email"), "pending", rs.getLong("pending"),
                "approved", rs.getLong("approved"))));
        return totals;
    }

    private Map<String, Object> submitInternal(ApprovalSubmitRequest request, UUID actorId,
        Integer explicitVersion, String submissionStatus, String historyAction,
        UUID previousSubmissionId) {
        validateSubmissionContext(request, actorId);
        String recordType = normalize(request.recordType());
        String action = normalize(request.action());
        Map<String, Object> policy = jdbc.queryForMap("""
            SELECT id,required_level_count,due_hours,allow_self_approval,downstream_action
            FROM auralife.approval_policies WHERE record_type=? AND action=? AND active=true
            """, recordType, action);
        UUID policyId = (UUID) policy.get("id");
        if (jdbc.queryForObject("""
            SELECT count(*) FROM auralife.approval_submissions
            WHERE record_type=? AND action=? AND record_id=? AND status IN
                ('DRAFT','SUBMITTED_FOR_REVIEW','UNDER_REVIEW','CHANGES_REQUESTED','RESUBMITTED')
            """, Integer.class, recordType, action, request.recordId()) > 0) {
            throw conflict("ACTIVE_SUBMISSION_EXISTS", "An active submission already exists for this record.");
        }
        int version = explicitVersion == null ? jdbc.queryForObject("""
            SELECT COALESCE(max(version),0)+1 FROM auralife.approval_submissions
            WHERE record_type=? AND action=? AND record_id=?
            """, Integer.class, recordType, action, request.recordId()) : explicitVersion;
        OffsetDateTime dueAt = OffsetDateTime.now(IndiaTime.ZONE)
            .plusHours(((Number) policy.get("due_hours")).longValue());
        UUID submissionId = jdbc.queryForObject("""
            INSERT INTO auralife.approval_submissions(policy_id,record_type,action,record_id,
                customer_id,case_episode_id,therapy_session_id,submitted_by,version,status,
                priority,payload,original_payload,due_at,previous_submission_id)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?)
            RETURNING id
            """, UUID.class, policyId, recordType, action, request.recordId(),
            request.customerId(), request.caseEpisodeId(), request.therapySessionId(), actorId,
            version, submissionStatus,             request.priority() == null ? "NORMAL" : request.priority(),
            json(request.payload()), json(request.originalPayload()), dueAt,
            previousSubmissionId);
        createLevels(submissionId, policyId, actorId,
            (Boolean) policy.get("allow_self_approval"));
        updateRecordStatus(recordType, request.recordId(), "PENDING_REVIEW");
        jdbc.update("""
            UPDATE auralife.approval_submissions SET current_assigned_reviewer=(
                SELECT reviewer_id FROM auralife.approval_levels
                WHERE submission_id=? AND level_number=1 AND reviewer_id IS NOT NULL
                ORDER BY created_at LIMIT 1)
            WHERE id=?
            """, submissionId, submissionId);
        history(submissionId, actorId, historyAction, null, submissionStatus, version,
            null, null, null);
        jdbc.update("""
            UPDATE auralife.session_reports SET approval_status='PENDING_REVIEW',
                approval_submission_id=?,approval_version=?,submitted_by=?,submitted_at=now(),
                updated_at=now()
            WHERE therapy_session_id=? AND ?='SESSION_REPORT'
            """, submissionId, version, actorId, request.recordId(), recordType);
        if (lifecycle.appliesTo(recordType)) {
            lifecycle.submit(recordType, request.recordId(), actorId, request.payload(), null);
        }
        jdbc.update("""
            UPDATE auralife.case_notes SET approval_status='PENDING_REVIEW',
                approval_submission_id=?,approval_version=?,updated_at=now()
            WHERE id=? AND ?='CASE_NOTE'
            """, submissionId, version, request.recordId(), recordType);
        notifyAssignedReviewers(submissionId, "New review submitted",
            "A new record is awaiting review.", "approval-submitted:" + submissionId);
        notifyAdmins("New review submitted",
            "A new record is awaiting review.", "approval-admin-submitted:" + submissionId);
        audit.record(actorId, "APPROVAL_SUBMITTED", "APPROVAL_SUBMISSION", submissionId,
            Map.of(), Map.of("recordType", recordType, "action", action, "version", version),
            null, "SUCCESS", null, null, null);
        return detailInternal(submissionId);
    }

    private void createLevels(UUID submissionId, UUID policyId, UUID actorId,
        boolean allowSelfApproval) {
        List<Map<String, Object>> levels = jdbc.queryForList("""
            SELECT level_number,required_role,required_count,sequential
            FROM auralife.approval_policy_levels WHERE policy_id=? ORDER BY level_number
            """, policyId);
        for (Map<String, Object> level : levels) {
            int levelNumber = ((Number) level.get("level_number")).intValue();
            int requiredCount = ((Number) level.get("required_count")).intValue();
            boolean sequential = (Boolean) level.get("sequential");
            for (int i = 0; i < requiredCount; i++) {
                UUID levelId = jdbc.queryForObject("""
                    INSERT INTO auralife.approval_levels(submission_id,level_number)
                    VALUES (?, ?) RETURNING id
                    """, UUID.class, submissionId, levelNumber);
                if (levelNumber == 1 || !sequential) {
                    UUID reviewer = selectEligibleReviewer(submissionId,
                        (String) level.get("required_role"), actorId, allowSelfApproval);
                    if (reviewer != null) {
                        assignLevel(submissionId, levelId, reviewer, actorId,
                            "Automatic reviewer assignment.");
                        if (reviewer.equals(actorId) && allowSelfApproval) {
                            audit.record(actorId, "APPROVAL_SELF_APPROVAL_EXCEPTION",
                                "APPROVAL_SUBMISSION", submissionId,
                                Map.of("allowSelfApproval", false),
                                Map.of("allowSelfApproval", true, "reviewerId", reviewer),
                                "Explicit policy configuration permits self approval.",
                                "SUCCESS", null, null, null);
                        }
                    }
                }
            }
        }
    }

    private void assignLevel(UUID submissionId, UUID levelId, UUID reviewerId,
        UUID actorId, String reason) {
        jdbc.update("""
            UPDATE auralife.approval_levels SET reviewer_id=?,updated_at=now()
            WHERE id=? AND reviewer_id IS NULL
            """, reviewerId, levelId);
        jdbc.update("""
            INSERT INTO auralife.approval_assignments(submission_id,reviewer_id,assigned_by,reason)
            VALUES (?, ?, ?, ?)
            """, submissionId, reviewerId, actorId, reason);
    }

    private UUID selectEligibleReviewer(UUID submissionId, String requiredRole, UUID actorId,
        boolean allowSelfApproval) {
        List<UUID> candidates = jdbc.query("""
            SELECT u.id FROM auralife.users u
            JOIN auralife.user_roles ur ON ur.user_id=u.id
            JOIN auralife.roles r ON r.id=ur.role_id
            WHERE r.code=? AND u.status='ACTIVE'
              AND (?=true OR u.id<>?)
              AND NOT EXISTS (
                SELECT 1 FROM auralife.approval_assignments aa
                WHERE aa.submission_id=? AND aa.reviewer_id=u.id AND aa.unassigned_at IS NULL
              )
            ORDER BY (
                SELECT count(*) FROM auralife.approval_levels al
                WHERE al.reviewer_id=u.id AND al.status IN ('PENDING','UNDER_REVIEW')
            ) ASC,u.email LIMIT 1
            """, (rs, row) -> rs.getObject("id", UUID.class),
            requiredRole, allowSelfApproval, actorId, submissionId);
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    private void approveLevel(Map<String, Object> submission, Map<String, Object> level,
        UUID actorId, ApprovalDecisionRequest request) {
        UUID submissionId = (UUID) submission.get("id");
        int currentLevel = ((Number) submission.get("current_level")).intValue();
        int version = ((Number) submission.get("version")).intValue();
        String oldStatus = (String) submission.get("status");
        jdbc.update("""
            UPDATE auralife.approval_levels SET status='APPROVED',comments=?,
                decided_at=now(),updated_at=now()
            WHERE id=? AND status IN ('PENDING','UNDER_REVIEW')
            """, request.comments(), level.get("id"));
        Map<String, Object> policyLevel = policyLevel((UUID) submission.get("policy_id"), currentLevel);
        int approvedCount = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.approval_levels
            WHERE submission_id=? AND level_number=? AND status='APPROVED'
            """, Integer.class, submissionId, currentLevel);
        int minimum = ((Number) policyLevel.get("minimum_approvals")).intValue();
        if (approvedCount < minimum) {
            history(submissionId, actorId, "APPROVED", oldStatus, oldStatus,
                version, request.comments(), null, null);
            return;
        }
        jdbc.update("""
            UPDATE auralife.approval_levels SET status='SKIPPED',updated_at=now()
            WHERE submission_id=? AND level_number=? AND status='PENDING'
            """, submissionId, currentLevel);
        int requiredLevelCount = ((Number) submission.get("required_level_count")).intValue();
        boolean allRequired = (Boolean) submission.get("all_required");
        if (allRequired && currentLevel < requiredLevelCount) {
            int nextLevel = currentLevel + 1;
            UUID nextReviewer = assignNextLevel(submissionId, (UUID) submission.get("policy_id"),
                nextLevel, actorId, (Boolean) submission.get("allow_self_approval"));
            jdbc.update("""
                UPDATE auralife.approval_submissions SET current_level=?,current_assigned_reviewer=?,
                    status='SUBMITTED_FOR_REVIEW',updated_at=now()
                WHERE id=? AND status=?
                """, nextLevel, nextReviewer, submissionId, oldStatus);
            history(submissionId, actorId, "APPROVED", oldStatus, "SUBMITTED_FOR_REVIEW",
                version, request.comments(), null, null);
            notifyLevelReviewers(submissionId, nextLevel, "Review level assigned",
                "A review is awaiting your decision.", "approval-level:" + submissionId + ":" + nextLevel);
        } else {
            jdbc.update("""
                UPDATE auralife.approval_submissions SET status='APPROVED',approved_at=now(),
                    updated_at=now() WHERE id=? AND status=?
                """, submissionId, oldStatus);
            applyDownstream(submission, actorId);
            if (lifecycle.appliesTo((String) submission.get("record_type"))) {
                lifecycle.lock((String) submission.get("record_type"),
                    (UUID) submission.get("record_id"), actorId, request.comments());
            }
            history(submissionId, actorId, "APPROVED", oldStatus, "APPROVED",
                version, request.comments(), null, null);
            notify((UUID) submission.get("submitted_by"), "Submission approved",
                "Your submission was approved.", "approval-approved:" + submissionId);
            notifyAdmins("Submission approved",
                "A submission completed its required approvals.",
                "approval-admin-approved:" + submissionId);
        }
    }

    private UUID assignNextLevel(UUID submissionId, UUID policyId, int levelNumber,
        UUID actorId, boolean allowSelfApproval) {
        Map<String, Object> policyLevel = policyLevel(policyId, levelNumber);
        String requiredRole = (String) policyLevel.get("required_role");
        List<UUID> levelIds = jdbc.query("""
            SELECT id FROM auralife.approval_levels
            WHERE submission_id=? AND level_number=? AND reviewer_id IS NULL
            ORDER BY created_at
            """, (rs, row) -> rs.getObject("id", UUID.class), submissionId, levelNumber);
        UUID first = null;
        for (UUID levelId : levelIds) {
            UUID reviewer = selectEligibleReviewer(submissionId, requiredRole, actorId,
                allowSelfApproval);
            if (reviewer != null) {
                assignLevel(submissionId, levelId, reviewer, actorId,
                    "Reviewer assignment for the next approval level.");
                if (first == null) first = reviewer;
            }
        }
        return first;
    }

    private void requestChanges(Map<String, Object> submission, Map<String, Object> level,
        UUID actorId, ApprovalDecisionRequest request) {
        UUID submissionId = (UUID) submission.get("id");
        String oldStatus = (String) submission.get("status");
        jdbc.update("""
            UPDATE auralife.approval_levels SET status='CHANGES_REQUESTED',comments=?,
            fields_requested=?::jsonb,decided_at=now(),updated_at=now()
            WHERE id=? AND status IN ('PENDING','UNDER_REVIEW')
            """, request.comments(), json(request.fields() == null ? List.of() : request.fields()),
            level.get("id"));
        jdbc.update("""
            UPDATE auralife.approval_submissions SET status='CHANGES_REQUESTED',updated_at=now()
            WHERE id=? AND status=?
            """, submissionId, oldStatus);
        updateRecordStatus((String) submission.get("record_type"),
            (UUID) submission.get("record_id"), "DRAFT");
        if (lifecycle.appliesTo((String) submission.get("record_type"))) {
            lifecycle.returnForCorrection((String) submission.get("record_type"),
                (UUID) submission.get("record_id"), actorId, request.comments());
        }
        history(submissionId, actorId, "CHANGES_REQUESTED", oldStatus, "CHANGES_REQUESTED",
            ((Number) submission.get("version")).intValue(), request.comments(),
            request.fields(), null);
        notify((UUID) submission.get("submitted_by"), "Changes requested",
            "A reviewer requested changes to your submission.",
            "approval-changes:" + submissionId);
        notifyAdmins("Changes requested",
            "A reviewer requested changes to a submission.",
            "approval-admin-changes:" + submissionId);
    }

    private void reject(Map<String, Object> submission, Map<String, Object> level,
        UUID actorId, ApprovalDecisionRequest request) {
        UUID submissionId = (UUID) submission.get("id");
        String oldStatus = (String) submission.get("status");
        jdbc.update("""
            UPDATE auralife.approval_levels SET status='REJECTED',comments=?,
                decided_at=now(),updated_at=now()
            WHERE id=? AND status IN ('PENDING','UNDER_REVIEW')
            """, request.comments(), level.get("id"));
        jdbc.update("""
            UPDATE auralife.approval_submissions SET status='REJECTED',rejected_at=now(),
                updated_at=now() WHERE id=? AND status=?
            """, submissionId, oldStatus);
        updateRecordStatus((String) submission.get("record_type"),
            (UUID) submission.get("record_id"), "DRAFT");
        if (lifecycle.appliesTo((String) submission.get("record_type"))) {
            lifecycle.returnForCorrection((String) submission.get("record_type"),
                (UUID) submission.get("record_id"), actorId,
                request.reason() == null ? request.comments() : request.reason());
        }
        history(submissionId, actorId, "REJECTED", oldStatus, "REJECTED",
            ((Number) submission.get("version")).intValue(), request.comments(),
            null, request.reason());
        notify((UUID) submission.get("submitted_by"), "Submission rejected",
            "Your submission was rejected.", "approval-rejected:" + submissionId);
        notifyAdmins("Submission rejected",
            "A submission was rejected.", "approval-admin-rejected:" + submissionId);
    }

    private void applyDownstream(Map<String, Object> submission, UUID actorId) {
        String downstream = (String) submission.get("downstream_action");
        if ("MARK_SESSION_REPORT_APPROVED".equals(downstream)) {
            jdbc.update("""
                UPDATE auralife.session_reports SET approval_status='APPROVED',
                    approval_submission_id=?,approval_version=?,approved_by=?,approved_at=now(),
                    updated_at=now()
                WHERE therapy_session_id=?
                """,                 submission.get("id"), submission.get("version"),
                actorId, submission.get("record_id"));
        } else if ("MARK_CASE_STATUS_APPROVED".equals(downstream)) {
            Map<String, Object> payload = jsonMap(submission.get("payload"));
            String targetStatus = (String) payload.get("targetStatus");
            String reason = (String) payload.get("reason");
            UUID caseId = (UUID) submission.get("record_id");
            String oldStatus = jdbc.queryForObject(
                "SELECT status FROM auralife.case_episodes WHERE id=? FOR UPDATE",
                String.class, caseId);
            if (!validCaseTransition(oldStatus, targetStatus)) {
                throw conflict("CASE_TRANSITION_INVALID",
                    "This case status transition is no longer permitted.");
            }
            jdbc.update("""
                UPDATE auralife.case_episodes SET status=?,completion_date=
                    CASE WHEN ? IN ('COMPLETED','CLOSED','CANCELLED','ARCHIVED')
                        THEN COALESCE(completion_date,current_date) ELSE NULL END,
                    updated_at=now() WHERE id=?
                """, targetStatus, targetStatus, caseId);
            jdbc.update("""
                INSERT INTO auralife.case_status_history(case_episode_id,from_status,to_status,
                    changed_by,reason) VALUES (?, ?, ?, ?, ?)
                """, caseId, oldStatus, targetStatus, actorId, reason);
            jdbc.update("""
                INSERT INTO auralife.case_timeline(
                  case_episode_id,event_type,title,description,actor_user_id,
                  event_reference,source_type,source_id)
                VALUES (?, 'STATUS_CHANGED','Case status changed',?,?,
                        ?, 'CASE_EPISODE', ?)
                ON CONFLICT DO NOTHING
                """, caseId, oldStatus + " to " + targetStatus, actorId,
                "case:" + caseId + ":status:" + oldStatus + ":" + targetStatus, caseId);
            Map<String, Object> next = new LinkedHashMap<>();
            next.put("status", targetStatus);
            next.put("reason", reason);
            audit.record(actorId, "CASE_STATUS_APPROVED", "CASE_EPISODE", caseId,
                Map.of("status", oldStatus), next,
                reason, "SUCCESS", null, null, null);
        } else if ("MARK_CASE_DOCUMENT_APPROVED".equals(downstream)) {
            jdbc.update("""
                UPDATE auralife.case_documents SET approval_status='APPROVED',
                    approval_submission_id=?,approval_version=?,approved_by=?,approved_at=now(),
                    updated_at=now() WHERE id=?
                """, submission.get("id"), submission.get("version"),
                actorId, submission.get("record_id"));
        } else if ("MARK_CASE_NOTE_APPROVED".equals(downstream)) {
            jdbc.update("""
                UPDATE auralife.case_notes SET approval_status='APPROVED',
                    approval_submission_id=?,approval_version=?,approved_by=?,approved_at=now(),
                    updated_at=now()
                WHERE id=? AND is_current=true
                """, submission.get("id"), submission.get("version"),
                actorId, submission.get("record_id"));
        } else if ("APPLY_HEALER_AVAILABILITY_CHANGE".equals(downstream)) {
            healerAvailabilityChanges.applyApproved(
                jsonMap(submission.get("payload")),
                (UUID) submission.get("submitted_by"),
                actorId
            );
        }
    }

    private void updateRecordStatus(String recordType, UUID recordId, String status) {
        if ("SESSION_REPORT".equals(recordType)) {
            jdbc.update("""
                UPDATE auralife.session_reports SET approval_status=?,updated_at=now()
                WHERE therapy_session_id=?
                """, status, recordId);
        } else if ("CASE_DOCUMENT".equals(recordType)) {
            jdbc.update("""
                UPDATE auralife.case_documents SET approval_status=?,updated_at=now()
                WHERE id=?
                """, status, recordId);
        } else if ("CASE_NOTE".equals(recordType)) {
            jdbc.update("""
                UPDATE auralife.case_notes SET approval_status=?,updated_at=now()
                WHERE id=? AND is_current=true
                """, status, recordId);
        }
    }

    private void updateDraftRecordLink(String recordType, UUID recordId,
        UUID submissionId, int version) {
        if ("SESSION_REPORT".equals(recordType)) {
            jdbc.update("""
                UPDATE auralife.session_reports SET approval_status='DRAFT',
                    approval_submission_id=?,approval_version=?,submitted_by=NULL,
                    submitted_at=NULL,updated_at=now()
                WHERE therapy_session_id=?
                """, submissionId, version, recordId);
        }
    }

    private boolean validCaseTransition(String current, String next) {
        if (current == null || next == null) return false;
        return switch (current) {
            case "DRAFT" -> List.of("PENDING_REVIEW", "CANCELLED").contains(next);
            case "PENDING_REVIEW" -> List.of("DRAFT", "APPROVED", "CANCELLED").contains(next);
            case "APPROVED" -> List.of("ACTIVE", "ON_HOLD", "CANCELLED").contains(next);
            case "ACTIVE" -> List.of("ON_HOLD", "COMPLETED", "CANCELLED").contains(next);
            case "ON_HOLD" -> List.of("ACTIVE", "COMPLETED", "CANCELLED").contains(next);
            case "COMPLETED" -> List.of("CLOSED", "REOPENED").contains(next);
            case "CLOSED" -> List.of("REOPENED").contains(next);
            case "REOPENED" -> List.of("ACTIVE", "ON_HOLD", "CANCELLED").contains(next);
            default -> false;
        };
    }

    private Map<String, Object> lockSubmission(UUID submissionId) {
        return jdbc.queryForMap("""
            SELECT s.*,p.required_level_count,p.all_required,p.due_hours,
                   p.allow_self_approval,p.downstream_action
            FROM auralife.approval_submissions s
            JOIN auralife.approval_policies p ON p.id=s.policy_id
            WHERE s.id=? FOR UPDATE OF s
            """, submissionId);
    }

    private Map<String, Object> currentLevelForReviewer(Map<String, Object> submission,
        UUID actorId) {
        int levelNumber = ((Number) submission.get("current_level")).intValue();
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT id,reviewer_id,status FROM auralife.approval_levels
            WHERE submission_id=? AND level_number=? AND reviewer_id=? FOR UPDATE
            """, submission.get("id"), levelNumber, actorId);
        if (rows.isEmpty()) {
            throw forbidden("REVIEW_NOT_ASSIGNED", "This review is not assigned to you.");
        }
        return rows.get(0);
    }

    private Map<String, Object> policyLevel(UUID policyId, int levelNumber) {
        return jdbc.queryForMap("""
            SELECT required_role,required_count,minimum_approvals,sequential
            FROM auralife.approval_policy_levels WHERE policy_id=? AND level_number=?
            """, policyId, levelNumber);
    }

    private void validateSubmissionContext(ApprovalSubmitRequest request, UUID actorId) {
        if (!hasRole(actorId, "HEALER")) return;
        String recordType = normalize(request.recordType());
        UUID recordId = request.recordId();
        UUID customerId = request.customerId();
        UUID caseId = request.caseEpisodeId();
        UUID sessionId = request.therapySessionId();

        if ("CASE_EPISODE".equals(recordType)) {
            caseId = recordId;
        } else if ("SESSION_REPORT".equals(recordType)) {
            sessionId = recordId;
        } else if ("OTHER".equals(recordType)
            && "HEALER_AVAILABILITY_CHANGE".equals(normalize(request.action()))) {
            if (customerId != null || caseId != null || sessionId != null) {
                throw bad("AVAILABILITY_CONTEXT_NOT_ALLOWED",
                    "Availability change requests cannot include customer, case, or session context.");
            }
            healerAvailabilityChanges.validateSubmissionPayload(actorId, request.payload());
            return;
        } else if ("CASE_DOCUMENT".equals(recordType)) {
            Map<String, Object> document = jdbc.query("""
                SELECT customer_id,case_episode_id,therapy_session_id
                FROM auralife.case_documents WHERE id=?
                """, (rs, row) -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("customerId", rs.getObject("customer_id", UUID.class));
                    item.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                    item.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
                    return item;
                },
                recordId).stream().findFirst()
                .orElseThrow(() -> bad("SUBMISSION_RECORD_NOT_FOUND", "The submitted document was not found."));
            customerId = mergeContext(customerId, (UUID) document.get("customerId"), "customer");
            caseId = mergeContext(caseId, (UUID) document.get("caseEpisodeId"), "case");
            sessionId = mergeContext(sessionId, (UUID) document.get("therapySessionId"), "session");
        } else if ("CASE_NOTE".equals(recordType)) {
            Map<String, Object> note = jdbc.query("""
                SELECT ce.customer_id,cn.case_episode_id,cn.therapy_session_id
                FROM auralife.case_notes cn
                JOIN auralife.case_episodes ce ON ce.id=cn.case_episode_id
                WHERE cn.id=?
                """, (rs, row) -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("customerId", rs.getObject("customer_id", UUID.class));
                    item.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                    item.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
                    return item;
                },
                recordId).stream().findFirst()
                .orElseThrow(() -> bad("SUBMISSION_RECORD_NOT_FOUND", "The submitted case note was not found."));
            customerId = mergeContext(customerId, (UUID) note.get("customerId"), "customer");
            caseId = mergeContext(caseId, (UUID) note.get("caseEpisodeId"), "case");
            sessionId = mergeContext(sessionId, (UUID) note.get("therapySessionId"), "session");
        } else if (caseId == null) {
            throw bad("CASE_ID_REQUIRED", "A case ID is required for this submission type.");
        }

        if (caseId != null) {
            Map<String, Object> caseContext = jdbc.query("""
                SELECT customer_id FROM auralife.case_episodes WHERE id=?
                """, (rs, row) -> Map.<String, Object>of(
                    "customerId", rs.getObject("customer_id", UUID.class)),
                caseId).stream().findFirst()
                .orElseThrow(() -> bad("SUBMISSION_CASE_NOT_FOUND", "The submitted case was not found."));
            customerId = mergeContext(customerId, (UUID) caseContext.get("customerId"), "customer");
            if (!caseAssigned(actorId, caseId)) {
                throw forbidden("CASE_NOT_ASSIGNED", "This case is not assigned to this healer.");
            }
        }

        if (sessionId != null) {
            Map<String, Object> sessionContext = jdbc.query("""
                SELECT a.customer_id,a.case_episode_id
                FROM auralife.therapy_sessions ts
                JOIN auralife.appointments a ON a.id=ts.appointment_id
                WHERE ts.id=?
                """, (rs, row) -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("customerId", rs.getObject("customer_id", UUID.class));
                    item.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                    return item;
                },
                sessionId).stream().findFirst()
                .orElseThrow(() -> bad("SUBMISSION_SESSION_NOT_FOUND", "The submitted session was not found."));
            customerId = mergeContext(customerId, (UUID) sessionContext.get("customerId"), "customer");
            caseId = mergeContext(caseId, (UUID) sessionContext.get("caseEpisodeId"), "case");
            if (!sessionAssigned(actorId, sessionId)) {
                throw forbidden("SESSION_NOT_ASSIGNED", "This session is not assigned to this healer.");
            }
        }

        if (customerId != null && caseId != null) {
            UUID caseCustomer = jdbc.queryForObject(
                "SELECT customer_id FROM auralife.case_episodes WHERE id=?", UUID.class, caseId);
            if (!customerId.equals(caseCustomer)) {
                throw bad("SUBMISSION_CONTEXT_MISMATCH", "Customer and case IDs do not match.");
            }
        }
    }

    private UUID mergeContext(UUID requested, UUID actual, String label) {
        if (requested != null && actual != null && !requested.equals(actual)) {
            throw bad("SUBMISSION_CONTEXT_MISMATCH",
                "The submitted " + label + " ID does not match the record context.");
        }
        return requested == null ? actual : requested;
    }

    private boolean caseAssigned(UUID actorId, UUID caseId) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.case_assignment_history cah
            JOIN auralife.healers h ON h.id=cah.healer_id
            WHERE cah.case_episode_id=? AND h.user_id=? AND cah.unassigned_at IS NULL
            """, Integer.class, caseId, actorId);
        return count != null && count > 0;
    }

    private boolean sessionAssigned(UUID actorId, UUID sessionId) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            JOIN auralife.healers h ON h.id=a.healer_id
            WHERE ts.id=? AND h.user_id=? AND EXISTS (
                SELECT 1 FROM auralife.case_assignment_history cah
                WHERE cah.case_episode_id=a.case_episode_id
                  AND cah.healer_id=h.id AND cah.unassigned_at IS NULL
            )
            """, Integer.class, sessionId, actorId);
        return count != null && count > 0;
    }

    private Map<String, Object> relatedContext(UUID customerId, UUID caseId,
        UUID sessionId) {
        Map<String, Object> related = new LinkedHashMap<>();
        if (customerId != null) {
            related.put("customer", jdbc.query("""
                SELECT id,full_name,phone_e164,guest_email
                FROM auralife.customers WHERE id=?
                """, (rs, row) -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("name", rs.getString("full_name"));
                    item.put("phone", rs.getString("phone_e164"));
                    item.put("email", rs.getString("guest_email"));
                    return item;
                }, customerId).stream().findFirst().orElse(Map.of()));
        }
        if (caseId != null) {
            related.put("case", jdbc.query("""
                SELECT id,customer_id,case_ref,title,status,start_date,completion_date
                FROM auralife.case_episodes WHERE id=?
                """, (rs, row) -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("customerId", rs.getObject("customer_id", UUID.class));
                    item.put("caseReference", rs.getString("case_ref"));
                    item.put("title", rs.getString("title"));
                    item.put("status", rs.getString("status"));
                    item.put("startDate", rs.getObject("start_date", LocalDate.class));
                    item.put("completionDate", rs.getObject("completion_date", LocalDate.class));
                    return item;
                }, caseId).stream().findFirst().orElse(Map.of()));
            related.put("caseTimeline", jdbc.query("""
                SELECT id,event_type,title,description,event_at
                FROM auralife.case_timeline WHERE case_episode_id=?
                ORDER BY event_at DESC,id DESC LIMIT 50
                """, (rs, row) -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("eventType", rs.getString("event_type"));
                    item.put("title", rs.getString("title"));
                    item.put("description", rs.getString("description"));
                    item.put("eventAt", rs.getObject("event_at", OffsetDateTime.class));
                    return item;
                }, caseId));
            related.put("caseStatusHistory", jdbc.query("""
                SELECT id,from_status,to_status,reason,changed_at
                FROM auralife.case_status_history WHERE case_episode_id=?
                ORDER BY changed_at DESC,id DESC LIMIT 50
                """, (rs, row) -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("fromStatus", rs.getString("from_status"));
                    item.put("toStatus", rs.getString("to_status"));
                    item.put("reason", rs.getString("reason"));
                    item.put("changedAt", rs.getObject("changed_at", OffsetDateTime.class));
                    return item;
                }, caseId));
        }
        if (sessionId != null) {
            related.put("session", jdbc.query("""
                SELECT ts.id,ts.status,ts.session_number,ts.actual_start_at,ts.actual_end_at,
                       a.scheduled_start_at,a.booking_reference,a.session_type
                FROM auralife.therapy_sessions ts
                JOIN auralife.appointments a ON a.id=ts.appointment_id
                WHERE ts.id=?
                """, (rs, row) -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("status", rs.getString("status"));
                    item.put("sessionNumber", rs.getObject("session_number", Integer.class));
                    item.put("actualStartAt", rs.getObject("actual_start_at", OffsetDateTime.class));
                    item.put("actualEndAt", rs.getObject("actual_end_at", OffsetDateTime.class));
                    item.put("scheduledStartAt",
                        rs.getObject("scheduled_start_at", OffsetDateTime.class));
                    item.put("bookingReference", rs.getString("booking_reference"));
                    item.put("sessionType", rs.getString("session_type"));
                    return item;
                }, sessionId).stream().findFirst().orElse(Map.of()));
            related.put("sessionReport", jdbc.query("""
                SELECT objectives,healer_observations,activities_performed,customer_feedback,
                       outcome,follow_up_recommendations,next_session_at,submitted_at
                FROM auralife.session_reports WHERE therapy_session_id=?
                """, (rs, row) -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("objectives", rs.getString("objectives"));
                    item.put("healerObservations", rs.getString("healer_observations"));
                    item.put("activitiesPerformed", rs.getString("activities_performed"));
                    item.put("customerFeedback", rs.getString("customer_feedback"));
                    item.put("outcome", rs.getString("outcome"));
                    item.put("followUpRecommendations",
                        rs.getString("follow_up_recommendations"));
                    item.put("nextSessionAt",
                        rs.getObject("next_session_at", OffsetDateTime.class));
                    item.put("submittedAt", rs.getObject("submitted_at", OffsetDateTime.class));
                    return item;
                }, sessionId).stream().findFirst().orElse(Map.of()));
        }
        return related;
    }

    private boolean canView(UUID actorId, Map<String, Object> submission) {
        if (hasRole(actorId, "ADMIN") || hasRole(actorId, "LEAD_PRACTITIONER")) return true;
        if (actorId.equals(submission.get("submitted_by"))) return true;
        int level = ((Number) submission.get("current_level")).intValue();
        return jdbc.queryForObject("""
            SELECT count(*) FROM auralife.approval_levels
            WHERE submission_id=? AND level_number=? AND reviewer_id=? AND status IN
                ('PENDING','UNDER_REVIEW','APPROVED','CHANGES_REQUESTED','REJECTED')
            """, Integer.class, submission.get("id"), level, actorId) > 0;
    }

    private boolean hasRole(UUID userId, String role) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.user_roles ur
            JOIN auralife.roles r ON r.id=ur.role_id
            WHERE ur.user_id=? AND r.code=?
            """, Integer.class, userId, role);
        return count != null && count > 0;
    }

    private Map<String, Object> queueSummary(UUID actorId, boolean healerOnly) {
        OffsetDateTime todayStart = LocalDate.now(IndiaTime.ZONE)
            .atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime tomorrow = todayStart.plusDays(1);
        String scope = "";
        List<Object> args = new ArrayList<>();
        args.add(todayStart);
        args.add(tomorrow);
        if (healerOnly) {
            scope = " WHERE s.submitted_by=? ";
            args.add(actorId);
        } else if (!hasRole(actorId, "ADMIN") && !hasRole(actorId, "LEAD_PRACTITIONER")) {
            scope = """
                 WHERE EXISTS (
                    SELECT 1 FROM auralife.approval_levels al
                    WHERE al.submission_id=s.id AND al.level_number=s.current_level
                      AND al.reviewer_id=?
                 )
                """;
            args.add(actorId);
        }
        return jdbc.queryForMap("""
            SELECT
              count(*) FILTER(WHERE s.status='SUBMITTED_FOR_REVIEW') AS pending_reviews,
              count(*) FILTER(WHERE s.status='UNDER_REVIEW') AS under_review,
              count(*) FILTER(WHERE s.status='CHANGES_REQUESTED') AS changes_requested,
              count(*) FILTER(WHERE s.status='RESUBMITTED') AS resubmitted,
              count(*) FILTER(WHERE s.status IN ('SUBMITTED_FOR_REVIEW','UNDER_REVIEW','RESUBMITTED')
                AND s.due_at<now()) AS overdue_reviews,
              count(*) FILTER(WHERE s.status='APPROVED') AS approved,
              count(*) FILTER(WHERE s.status='APPROVED' AND s.approved_at>=? AND s.approved_at<?) AS approved_today,
              count(*) FILTER(WHERE s.status='REJECTED') AS rejected_items
            FROM auralife.approval_submissions s
            """ + scope, args.toArray());
    }

    @Scheduled(cron = "${app.approvals.overdue-cron:0 0 * * * *}")
    @Transactional
    public void notifyOverdueReviews() {
        String today = LocalDate.now(IndiaTime.ZONE).toString();
        List<UUID> overdue = jdbc.query("""
            SELECT DISTINCT current_assigned_reviewer
            FROM auralife.approval_submissions
            WHERE status IN ('SUBMITTED_FOR_REVIEW','UNDER_REVIEW','RESUBMITTED')
              AND due_at IS NOT NULL AND due_at<now()
              AND current_assigned_reviewer IS NOT NULL
            """, (rs, row) -> rs.getObject("current_assigned_reviewer", UUID.class));
        for (UUID reviewer : overdue) {
            List<UUID> submissions = jdbc.query("""
                SELECT id FROM auralife.approval_submissions
                WHERE status IN ('SUBMITTED_FOR_REVIEW','UNDER_REVIEW','RESUBMITTED')
                  AND due_at IS NOT NULL AND due_at<now()
                  AND current_assigned_reviewer=?
                """, (rs, row) -> rs.getObject("id", UUID.class), reviewer);
            for (UUID submissionId : submissions) {
                notify(reviewer, "Review overdue",
                    "A review assigned to you is overdue.",
                    "approval-overdue:" + submissionId + ":" + today);
                notifyAdmins("Review overdue",
                    "A review is overdue.", "approval-admin-overdue:" + submissionId + ":" + today);
            }
        }
    }

    private String queueOrder(String sort, String direction) {
        String column = switch (sort == null ? "" : sort.trim()) {
            case "dueAt" -> "s.due_at";
            case "status" -> "s.status";
            case "priority" -> "s.priority";
            case "customerName" -> "c.full_name";
            case "caseReference" -> "ce.case_ref";
            case "recordType" -> "s.record_type";
            case "version" -> "s.version";
            default -> "s.submitted_at";
        };
        String dir = "ASC".equalsIgnoreCase(direction) ? "ASC" : "DESC";
        return column + " " + dir + " NULLS LAST";
    }

    private void notifyAssignedReviewers(UUID submissionId, String title, String body,
        String dedupePrefix) {
        List<UUID> reviewers = jdbc.query("""
            SELECT DISTINCT reviewer_id FROM auralife.approval_levels
            WHERE submission_id=? AND reviewer_id IS NOT NULL
            """, (rs, row) -> rs.getObject("reviewer_id", UUID.class), submissionId);
        for (UUID reviewer : reviewers) {
            notify(reviewer, title, body, dedupePrefix + ":" + reviewer);
        }
    }

    private void notifyLevelReviewers(UUID submissionId, int levelNumber, String title,
        String body, String dedupePrefix) {
        List<UUID> reviewers = jdbc.query("""
            SELECT DISTINCT reviewer_id FROM auralife.approval_levels
            WHERE submission_id=? AND level_number=? AND reviewer_id IS NOT NULL
            """, (rs, row) -> rs.getObject("reviewer_id", UUID.class),
            submissionId, levelNumber);
        for (UUID reviewer : reviewers) {
            notify(reviewer, title, body, dedupePrefix + ":" + reviewer);
        }
    }

    private void notifyAdmins(String title, String body, String dedupePrefix) {
        List<UUID> admins = jdbc.query("""
            SELECT DISTINCT u.id FROM auralife.users u
            JOIN auralife.user_roles ur ON ur.user_id=u.id
            JOIN auralife.roles r ON r.id=ur.role_id
            WHERE r.code='ADMIN' AND u.status='ACTIVE'
            """, (rs, row) -> rs.getObject("id", UUID.class));
        for (UUID admin : admins) {
            notify(admin, title, body, dedupePrefix + ":" + admin);
        }
    }

    private void notify(UUID userId, String title, String body, String dedupeKey) {
        jdbc.update("""
            INSERT INTO auralife.notifications(user_id,category,title,body,dedupe_key)
            VALUES (?, 'APPROVAL', ?, ?, ?)
            ON CONFLICT (user_id,dedupe_key) DO NOTHING
            """, userId, title, body, dedupeKey);
        String email = jdbc.query("""
            SELECT email FROM auralife.users WHERE id=?
            """, (rs, row) -> rs.getString("email"), userId).stream()
            .findFirst().orElse(null);
        notifications.enqueueWorkflowEmail(email, title, body,
            "approval-email:" + dedupeKey);
    }

    private void history(UUID submissionId, UUID actorId, String action,
        String previousStatus, String newStatus, int version, String comments,
        List<String> fields, String reason) {
        jdbc.update("""
            INSERT INTO auralife.approval_history(submission_id,actor_id,action,
                previous_status,new_status,submission_version,comments,fields_requested,reason)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)
            """, submissionId, actorId, action, previousStatus, newStatus, version,
            comments, json(fields == null ? List.of() : fields), reason);
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value == null ? Map.of() : value);
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("Approval data is not serializable.", ex);
        }
    }

    private Map<String, Object> jsonMap(Object value) {
        if (value == null) return Map.of();
        try {
            return mapper.readValue(String.valueOf(value),
                new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("Approval JSON is invalid.", ex);
        }
    }

    private List<Object> jsonList(Object value) {
        if (value == null) return List.of();
        try {
            return mapper.readValue(String.valueOf(value),
                new tools.jackson.core.type.TypeReference<List<Object>>() {});
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("Approval JSON is invalid.", ex);
        }
    }

    private String normalize(String value) {
        if (!StringUtils.hasText(value)) {
            throw bad("VALUE_REQUIRED", "A value is required.");
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    private ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    private ApiException forbidden(String code, String message) {
        return new ApiException(HttpStatus.FORBIDDEN, code, message);
    }
}
