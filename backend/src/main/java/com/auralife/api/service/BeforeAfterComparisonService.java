package com.auralife.api.service;

import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.CustomerRepository;
import com.auralife.api.repository.HealerRepository;
import com.auralife.api.time.IndiaTime;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class BeforeAfterComparisonService {
    public enum AccessRole {
        ADMIN, LEAD_PRACTITIONER, HEALER, CUSTOMER
    }

    private void attachSessionNotes(UUID caseId, AccessRole role,
        List<Map<String, Object>> assessments) {
        boolean customerView = role == AccessRole.CUSTOMER;
        List<Map<String, Object>> notes = jdbc.query("""
            SELECT cn.entry_type,cn.content,cn.therapy_session_id::text AS therapy_session_id,
                   cn.progress_payload::text
            FROM auralife.case_notes cn
            WHERE cn.case_episode_id=? AND cn.is_current=true
              AND cn.entry_type IN ('CUSTOMER_FEEDBACK','OBSERVATION')
              AND cn.approval_status<>'DRAFT'
              AND (?=false OR (cn.entry_type='CUSTOMER_FEEDBACK'
                               AND cn.approval_status='APPROVED'
                               AND cn.shared_with_customer=true))
            ORDER BY cn.recorded_at DESC,cn.created_at DESC
            """, (rs, row) -> {
                Map<String, Object> note = new LinkedHashMap<>();
                note.put("entryType", rs.getString("entry_type"));
                note.put("content", rs.getString("content"));
                note.put("therapySessionId", rs.getString("therapy_session_id"));
                note.put("payload", parsePayload(rs.getString("progress_payload")));
                return note;
            }, caseId, customerView);
        for (Map<String, Object> note : notes) {
            Object sessionId = note.get("therapySessionId");
            if (sessionId == null) continue;
            for (Map<String, Object> assessment : assessments) {
                if (!"SESSION_UPDATE".equals(assessment.get("type"))
                    || !sessionId.equals(assessment.get("therapySessionId"))) continue;
                Map<String, Object> notePayload = mapValue(note.get("payload"));
                if ("CUSTOMER_FEEDBACK".equals(note.get("entryType"))) {
                    if (!hasText(assessment.get("customerFeedback"))) {
                        Object feedback = notePayload.get("customerFeedback");
                        assessment.put("customerFeedback",
                            hasText(feedback) ? feedback : note.get("content"));
                    }
                } else if (!customerView && !hasText(assessment.get("healerObservations"))) {
                    Object observation = notePayload.get("practitionerObservations");
                    assessment.put("healerObservations",
                        hasText(observation) ? observation : note.get("content"));
                }
            }
        }
    }

    private static final String LOWER_IS_BETTER = "LOWER_IS_BETTER";
    private static final String HIGHER_IS_BETTER = "HIGHER_IS_BETTER";

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final AuditTrailService audit;
    private final CustomerRepository customers;
    private final HealerRepository healers;

    public BeforeAfterComparisonService(JdbcTemplate jdbc, ObjectMapper mapper,
        AuditTrailService audit, CustomerRepository customers, HealerRepository healers) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.audit = audit;
        this.customers = customers;
        this.healers = healers;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> cases(UUID actorId, AccessRole role) {
        return switch (role) {
            case ADMIN, LEAD_PRACTITIONER -> jdbc.query("""
                SELECT ce.id,ce.case_ref,ce.title,ce.status,ce.start_date,ce.completion_date,
                       ce.primary_wellness_concern,ce.primary_ailment,
                       c.id AS customer_id,c.full_name AS customer_name,
                       h.display_name AS healer_name
                FROM auralife.case_episodes ce
                JOIN auralife.customers c ON c.id=ce.customer_id
                LEFT JOIN auralife.healers h ON h.id=ce.healer_id
                ORDER BY ce.start_date DESC,ce.created_at DESC
                """, this::mapCase);
            case HEALER -> {
                UUID healerId = healerId(actorId);
                yield jdbc.query("""
                    SELECT ce.id,ce.case_ref,ce.title,ce.status,ce.start_date,ce.completion_date,
                           ce.primary_wellness_concern,ce.primary_ailment,
                           c.id AS customer_id,c.full_name AS customer_name,
                           h.display_name AS healer_name
                    FROM auralife.case_episodes ce
                    JOIN auralife.customers c ON c.id=ce.customer_id
                    LEFT JOIN auralife.healers h ON h.id=ce.healer_id
                    WHERE EXISTS (
                        SELECT 1 FROM auralife.case_assignment_history cah
                        WHERE cah.case_episode_id=ce.id AND cah.healer_id=?
                          AND cah.unassigned_at IS NULL
                    )
                    ORDER BY ce.start_date DESC,ce.created_at DESC
                    """, this::mapCase, healerId);
            }
            case CUSTOMER -> {
                UUID customerId = customerId(actorId);
                yield jdbc.query("""
                    SELECT ce.id,ce.case_ref,ce.title,ce.status,ce.start_date,ce.completion_date,
                           ce.primary_wellness_concern,ce.primary_ailment,
                           c.id AS customer_id,c.full_name AS customer_name,
                           h.display_name AS healer_name
                    FROM auralife.case_episodes ce
                    JOIN auralife.customers c ON c.id=ce.customer_id
                    LEFT JOIN auralife.healers h ON h.id=ce.healer_id
                    WHERE ce.customer_id=?
                    ORDER BY ce.start_date DESC,ce.created_at DESC
                    """, this::mapCase, customerId);
            }
        };
    }

    @Transactional(readOnly = true)
    public Map<String, Object> comparison(UUID caseId, UUID actorId, AccessRole role,
        String beforeId, String afterId) {
        authorizeCase(caseId, actorId, role);
        Map<String, Object> caseData = caseDetail(caseId);
        Map<String, Object> initialAssessment = role == AccessRole.CUSTOMER
            ? null : initialAssessment(caseId);
        List<Map<String, Object>> assessments = loadAssessments(caseId, role, initialAssessment);

        Map<String, Object> baseline = assessments.stream()
            .filter(item -> "BASELINE".equals(item.get("type")))
            .findFirst().orElse(null);
        Map<String, Object> before = chooseAssessment(assessments, beforeId, baseline, false);
        Map<String, Object> after = chooseAssessment(assessments, afterId, baseline, true);
        if (before != null && after != null && before.get("id").equals(after.get("id"))) {
            throw bad("ASSESSMENT_SELECTION_INVALID",
                "Choose two different assessments for comparison.");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("case", caseData);
        result.put("initialAssessment", initialAssessment);
        result.put("assessments", assessments);
        result.put("before", before);
        result.put("after", after);
        result.put("metrics", compareMetrics(metricList(before), metricList(after)));
        result.put("trend", trend(assessments));
        result.put("finalReportApproval",
            after != null && "FINAL_REVIEW".equals(after.get("type"))
                ? approvalStatus(caseId, before, after) : null);
        result.put("generatedAt", OffsetDateTime.now(IndiaTime.ZONE));
        result.put("customerView", role == AccessRole.CUSTOMER);
        return result;
    }

    @Transactional
    public Map<String, Object> approveFinalReport(UUID caseId, UUID actorId,
        String beforeId, String afterId) {
        Map<String, Object> comparison = comparison(caseId, actorId,
            AccessRole.LEAD_PRACTITIONER, beforeId, afterId);
        Map<String, Object> before = mapValue(comparison.get("before"));
        Map<String, Object> after = mapValue(comparison.get("after"));
        if (!"BASELINE".equals(before.get("type"))
            || !"FINAL_REVIEW".equals(after.get("type"))) {
            throw new ApiException(HttpStatus.CONFLICT, "FINAL_REPORT_APPROVAL_UNAVAILABLE",
                "Only a Day 1 baseline and a recorded final review can be approved.");
        }
        Map<String, Object> existing = mapValue(comparison.get("finalReportApproval"));
        if (Boolean.TRUE.equals(existing.get("approved"))) return existing;

        OffsetDateTime approvedAt = OffsetDateTime.now(IndiaTime.ZONE);
        audit.record(actorId, "BEFORE_AFTER_FINAL_REPORT_APPROVED", "CASE_EPISODE",
            caseId, Map.of(), Map.of("approved", true,
                "beforeId", before.get("id"), "afterId", after.get("id"),
                "approvedAt", approvedAt), null, "SUCCESS", null, null, null);
        return approvalStatus(caseId, before, after);
    }

    @Transactional
    public byte[] report(UUID caseId, UUID actorId, AccessRole role, String beforeId,
        String afterId, String language) {
        Map<String, Object> comparison = comparison(caseId, actorId, role, beforeId, afterId);
        String reportLanguage = "TA".equalsIgnoreCase(language) ? "TA" : "EN";
        String practitioner = practitionerName(actorId);
        audit.record(actorId, "BEFORE_AFTER_COMPARISON_REPORT_GENERATED", "CASE_EPISODE",
            caseId, Map.of(), Map.of("language", reportLanguage,
                "beforeId", mapValue(comparison.get("before")).getOrDefault("id", ""),
                "afterId", mapValue(comparison.get("after")).getOrDefault("id", "")),
            null, "SUCCESS", null, null, null);
        return renderPdf(comparison, practitioner, reportLanguage,
            role == AccessRole.CUSTOMER);
    }

    static List<Map<String, Object>> compareMetrics(List<Map<String, Object>> beforeMetrics,
        List<Map<String, Object>> afterMetrics) {
        Map<String, Map<String, Object>> beforeByKey = metricsByKey(beforeMetrics);
        Map<String, Map<String, Object>> afterByKey = metricsByKey(afterMetrics);
        Map<String, Boolean> keys = new LinkedHashMap<>();
        beforeByKey.keySet().forEach(key -> keys.put(key, true));
        afterByKey.keySet().forEach(key -> keys.putIfAbsent(key, true));

        List<Map<String, Object>> comparisons = new ArrayList<>();
        for (String key : keys.keySet()) {
            Map<String, Object> before = beforeByKey.get(key);
            Map<String, Object> after = afterByKey.get(key);
            Map<String, Object> preferred = before == null ? after : before;
            Number beforeValue = number(before == null ? null : before.get("value"));
            Number afterValue = number(after == null ? null : after.get("value"));
            Object beforeScale = before == null ? null : before.get("scale");
            Object afterScale = after == null ? null : after.get("scale");
            String direction = text(preferred.get("direction"));
            boolean scalesMatch = before != null && after != null
                && hasScale(beforeScale) && hasScale(afterScale)
                && scalesCompatible(beforeScale, afterScale)
                && direction.equals(text(after.get("direction")))
                && (LOWER_IS_BETTER.equals(direction) || HIGHER_IS_BETTER.equals(direction));
            boolean valuesValid = scalesMatch && withinScale(beforeValue, beforeScale)
                && withinScale(afterValue, afterScale);
            Double difference = !valuesValid ? null
                : afterValue.doubleValue() - beforeValue.doubleValue();
            Double improvementPercent = null;
            String status = "INSUFFICIENT_DATA";
            if (valuesValid && difference != null) {
                double signedImprovement = LOWER_IS_BETTER.equals(direction)
                    ? -difference : difference;
                status = signedImprovement > 0 ? "IMPROVEMENT"
                    : signedImprovement < 0 ? "DETERIORATION" : "NO_CHANGE";
                if (beforeValue.doubleValue() != 0) {
                    improvementPercent = (signedImprovement
                        / beforeValue.doubleValue()) * 100;
                }
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("metricKey", key);
            row.put("label", preferred.get("label") == null ? key : preferred.get("label"));
            row.put("direction", direction);
            row.put("beforeValue", beforeValue);
            row.put("afterValue", afterValue);
            row.put("difference", difference);
            row.put("improvementPercent", improvementPercent);
            row.put("scale", beforeScale == null ? afterScale : beforeScale);
            row.put("afterScale", afterScale);
            row.put("scaleCompatible", scalesMatch);
            row.put("status", status);
            row.put("definition", preferred.get("definition") == null
                ? preferred.get("description") : preferred.get("definition"));
            comparisons.add(row);
        }
        return comparisons;
    }

    private List<Map<String, Object>> loadAssessments(UUID caseId, AccessRole role,
        Map<String, Object> initialAssessment) {
        boolean customerView = role == AccessRole.CUSTOMER;
        List<Map<String, Object>> records = jdbc.query("""
            SELECT cn.id::text AS id,cn.entry_type,cn.content,cn.recorded_at,
                   cn.approval_status,cn.shared_with_customer,cn.progress_payload::text,
                   cn.therapy_session_id::text AS therapy_session_id,ts.session_number
            FROM auralife.case_notes cn
            LEFT JOIN auralife.therapy_sessions ts ON ts.id=cn.therapy_session_id
            WHERE cn.case_episode_id=? AND cn.is_current=true
              AND cn.entry_type IN ('BASELINE','SESSION_UPDATE')
              AND (cn.entry_type='BASELINE' OR cn.approval_status<>'DRAFT')
              AND (?=false OR (cn.approval_status='APPROVED'
                               AND cn.shared_with_customer=true))
            ORDER BY cn.recorded_at,cn.created_at
            """, this::mapAssessment, caseId, customerView);

        Map<String, Object> baseline = records.stream()
            .filter(item -> "BASELINE".equals(item.get("type"))).findFirst().orElse(null);
        if (baseline != null && initialAssessment != null) {
            baseline.put("assessmentDate", initialAssessment.get("createdAt"));
            baseline.put("initialClinicalAssessment", initialAssessment.get("payload"));
            List<Map<String, Object>> measurements = metricList(baseline);
            if (measurements.isEmpty()) {
                baseline.put("measurements",
                    measurementList(payload(initialAssessment.get("payload"))));
            }
        }

        attachSessionNotes(caseId, role, records);
        if (!customerView) {
            records.addAll(loadCompletedFinalReviews(caseId));
        } else {
            records.addAll(loadSharedFinalReviews(caseId));
        }
        records.sort(Comparator.comparing(item -> dateValue(item.get("assessmentDate")),
            Comparator.nullsLast(Comparator.naturalOrder())));
        return records;
    }

    private List<Map<String, Object>> loadCompletedFinalReviews(UUID caseId) {
        return jdbc.query("""
            SELECT hc.id::text AS id,hc.actual_review_date,hc.scheduled_date,
                   hc.customer_feedback,hc.healer_observations,hc.progress_summary,
                   hc.next_recommended_action,hc.review_status
            FROM auralife.healing_checkpoints hc
            WHERE hc.case_episode_id=? AND hc.checkpoint_type='FINAL_REVIEW'
              AND hc.review_status='COMPLETED'
              AND (NULLIF(trim(hc.customer_feedback),'') IS NOT NULL
                   OR NULLIF(trim(hc.healer_observations),'') IS NOT NULL
                   OR NULLIF(trim(hc.progress_summary),'') IS NOT NULL)
            ORDER BY COALESCE(hc.actual_review_date,hc.scheduled_date),hc.created_at
            """, this::mapFinalReview, caseId);
    }

    private List<Map<String, Object>> loadSharedFinalReviews(UUID caseId) {
        return jdbc.query("""
            SELECT hc.id::text AS id,hc.actual_review_date,hc.scheduled_date,
                   hc.customer_feedback,hc.review_status,
                   NULL::text AS healer_observations,NULL::text AS progress_summary,
                   NULL::text AS next_recommended_action
            FROM auralife.healing_checkpoints hc
            WHERE hc.case_episode_id=? AND hc.checkpoint_type='FINAL_REVIEW'
              AND hc.review_status='COMPLETED'
              AND NULLIF(trim(hc.customer_feedback),'') IS NOT NULL
            ORDER BY COALESCE(hc.actual_review_date,hc.scheduled_date),hc.created_at
            """, (rs, row) -> {
                Map<String, Object> item = mapFinalReview(rs, row);
                item.remove("healerObservations");
                item.remove("practitionerRemarks");
                return item;
            }, caseId);
    }

    private Map<String, Object> initialAssessment(UUID caseId) {
        return jdbc.query("""
            SELECT id::text AS id,status,payload::text,created_at,version_number
            FROM auralife.clinical_documentation_records
            WHERE case_episode_id=? AND entry_type='INITIAL_ASSESSMENT'
              AND is_current=true
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getString("id"));
                item.put("status", rs.getString("status"));
                item.put("payload", parsePayload(rs.getString("payload")));
                item.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                item.put("versionNumber", rs.getInt("version_number"));
                return item;
            }, caseId).stream().findFirst().orElse(null);
    }

    private Map<String, Object> mapAssessment(ResultSet rs, int row) throws SQLException {
        String type = rs.getString("entry_type");
        Map<String, Object> payload = parsePayload(rs.getString("progress_payload"));
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", rs.getString("id"));
        item.put("type", type);
        item.put("label", "BASELINE".equals(type) ? "Day 1 baseline" : "Progress assessment");
        item.put("assessmentDate", rs.getObject("recorded_at", OffsetDateTime.class));
        item.put("sessionNumber", rs.getObject("session_number"));
        item.put("therapySessionId", rs.getString("therapy_session_id"));
        item.put("approvalStatus", rs.getString("approval_status"));
        item.put("content", rs.getString("content"));
        item.put("payload", payload);
        item.put("measurements", measurementList(payload));
        item.put("customerFeedback", payload.get("customerFeedback"));
        item.put("customerExperience", payload.get("customerReportedExperience"));
        item.put("customerSatisfaction", payload.get("customerSatisfaction"));
        item.put("selfReportedChanges", payload.get("symptomChanges"));
        item.put("additionalComments", payload.get("additionalComments"));
        item.put("healerObservations", payload.get("practitionerObservations"));
        return item;
    }

    private Map<String, Object> mapFinalReview(ResultSet rs, int row) throws SQLException {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("progressSummary", rs.getString("progress_summary"));
        payload.put("nextRecommendedAction", rs.getString("next_recommended_action"));
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", rs.getString("id"));
        item.put("type", "FINAL_REVIEW");
        item.put("label", "Completed final review");
        item.put("assessmentDate", rs.getObject("actual_review_date", LocalDate.class) == null
            ? rs.getObject("scheduled_date", LocalDate.class)
            : rs.getObject("actual_review_date", LocalDate.class));
        item.put("sessionNumber", null);
        item.put("approvalStatus", rs.getString("review_status"));
        item.put("content", rs.getString("progress_summary"));
        item.put("payload", payload);
        item.put("measurements", List.of());
        item.put("customerFeedback", rs.getString("customer_feedback"));
        item.put("customerExperience", null);
        item.put("customerSatisfaction", null);
        item.put("selfReportedChanges", null);
        item.put("additionalComments", null);
        item.put("healerObservations", rs.getString("healer_observations"));
        item.put("practitionerRemarks", rs.getString("next_recommended_action"));
        return item;
    }

    private Map<String, Object> caseDetail(UUID caseId) {
        return jdbc.query("""
            SELECT ce.id,ce.case_ref,ce.title,ce.status,ce.start_date,ce.completion_date,
                   ce.primary_wellness_concern,ce.primary_ailment,
                   c.id AS customer_id,c.full_name AS customer_name,
                   h.display_name AS healer_name
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id=ce.customer_id
            LEFT JOIN auralife.healers h ON h.id=ce.healer_id
            WHERE ce.id=?
            """, this::mapCase, caseId).stream().findFirst()
            .orElseThrow(() -> bad("CASE_NOT_FOUND", "The healing case was not found."));
    }

    private Map<String, Object> mapCase(ResultSet rs, int row) throws SQLException {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", rs.getObject("id", UUID.class));
        item.put("caseRef", rs.getString("case_ref"));
        item.put("title", rs.getString("title"));
        item.put("status", rs.getString("status"));
        item.put("startDate", rs.getObject("start_date", LocalDate.class));
        item.put("completionDate", rs.getObject("completion_date", LocalDate.class));
        item.put("primaryConcern", rs.getString("primary_wellness_concern") != null
            ? rs.getString("primary_wellness_concern") : rs.getString("primary_ailment"));
        item.put("customerId", rs.getObject("customer_id", UUID.class));
        item.put("customerName", rs.getString("customer_name"));
        item.put("healerName", rs.getString("healer_name"));
        return item;
    }

    private Map<String, Object> chooseAssessment(List<Map<String, Object>> assessments,
        String id, Map<String, Object> baseline, boolean latestDefault) {
        if (StringUtils.hasText(id)) {
            return assessments.stream().filter(item -> id.equals(item.get("id")))
                .findFirst().orElseThrow(() -> bad("ASSESSMENT_NOT_FOUND",
                    "The selected assessment is not available for this case."));
        }
        if (!latestDefault) return baseline;
        return assessments.stream().filter(item -> !"BASELINE".equals(item.get("type")))
            .max(Comparator.comparing(item -> dateValue(item.get("assessmentDate")),
                Comparator.nullsFirst(Comparator.naturalOrder())))
            .orElse(null);
    }

    private List<Map<String, Object>> trend(List<Map<String, Object>> assessments) {
        List<Map<String, Object>> points = new ArrayList<>();
        for (Map<String, Object> assessment : assessments) {
            if (!"SESSION_UPDATE".equals(assessment.get("type"))) continue;
            for (Map<String, Object> metric : metricList(assessment)) {
                Map<String, Object> point = new LinkedHashMap<>();
                point.put("entryId", assessment.get("id"));
                point.put("assessmentDate", assessment.get("assessmentDate"));
                point.put("sessionNumber", assessment.get("sessionNumber"));
                point.put("metricKey", metric.get("metricKey"));
                point.put("label", metric.get("label"));
                point.put("value", number(metric.get("value")));
                point.put("scale", metric.get("scale"));
                points.add(point);
            }
        }
        return points;
    }

    private void authorizeCase(UUID caseId, UUID actorId, AccessRole role) {
        if (role == AccessRole.ADMIN || role == AccessRole.LEAD_PRACTITIONER) {
            Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM auralife.case_episodes WHERE id=?",
                Integer.class, caseId);
            if (count == null || count == 0) {
                throw bad("CASE_NOT_FOUND", "The healing case was not found.");
            }
            return;
        }
        UUID subjectId = role == AccessRole.CUSTOMER
            ? customerId(actorId) : healerId(actorId);
        String sql = role == AccessRole.CUSTOMER ? """
            SELECT count(*) FROM auralife.case_episodes
            WHERE id=? AND customer_id=?
            """ : """
            SELECT count(*) FROM auralife.case_assignment_history
            WHERE case_episode_id=? AND healer_id=? AND unassigned_at IS NULL
            """;
        Integer count = jdbc.queryForObject(sql, Integer.class, caseId, subjectId);
        if (count == null || count == 0) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                role == AccessRole.CUSTOMER ? "CASE_NOT_OWNED" : "CASE_NOT_ASSIGNED",
                role == AccessRole.CUSTOMER
                    ? "This case is not linked to your account."
                    : "This healer is not authorized to access the case.");
        }
    }

    private UUID customerId(UUID actorId) {
        return customers.findByUserId(actorId)
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "CUSTOMER_PROFILE_NOT_FOUND", "No customer profile is linked to this login."))
            .getId();
    }

    private UUID healerId(UUID actorId) {
        return healers.findByUserId(actorId)
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND", "No active healer profile is linked to this login."))
            .getId();
    }

    private String practitionerName(UUID actorId) {
        return jdbc.query("""
            SELECT COALESCE(NULLIF(trim(h.display_name),''),u.email)
            FROM auralife.users u
            LEFT JOIN auralife.healers h ON h.user_id=u.id
            WHERE u.id=?
            """, (rs, row) -> rs.getString(1), actorId).stream().findFirst()
            .orElse("Authorized practitioner");
    }

    private Map<String, Object> approvalStatus(UUID caseId, Map<String, Object> before,
        Map<String, Object> after) {
        if (before == null || after == null) return Map.of("approved", false);
        return jdbc.query("""
            SELECT a.actor_user_id,
                   COALESCE(NULLIF(trim(h.display_name),''),u.email) AS approver,
                   a.created_at
            FROM auralife.audit_logs a
            LEFT JOIN auralife.users u ON u.id=a.actor_user_id
            LEFT JOIN auralife.healers h ON h.user_id=u.id
            WHERE a.resource_type='CASE_EPISODE' AND a.resource_id=?
              AND a.action='BEFORE_AFTER_FINAL_REPORT_APPROVED'
              AND a.new_value->>'beforeId'=? AND a.new_value->>'afterId'=?
              AND a.operation_result='SUCCESS'
            ORDER BY a.created_at DESC,a.id DESC
            LIMIT 1
            """, (rs, row) -> {
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("approved", true);
                result.put("approvedByUserId", rs.getObject("actor_user_id", UUID.class));
                result.put("approvedBy", rs.getString("approver"));
                result.put("approvedAt", rs.getObject("created_at", OffsetDateTime.class));
                return result;
            }, caseId, String.valueOf(before.get("id")), String.valueOf(after.get("id")))
            .stream().findFirst().orElse(Map.of("approved", false));
    }

    private byte[] renderPdf(Map<String, Object> data, String practitioner,
        String language, boolean customerView) {
        boolean tamil = "TA".equals(language);
        Map<String, Object> caseData = mapValue(data.get("case"));
        Map<String, Object> initialAssessment = mapValue(data.get("initialAssessment"));
        Map<String, Object> initialPayload = mapValue(initialAssessment.get("payload"));
        Map<String, Object> before = mapValue(data.get("before"));
        Map<String, Object> after = mapValue(data.get("after"));
        List<Map<String, Object>> metrics = mapList(data.get("metrics"));
        List<Map<String, Object>> trend = mapList(data.get("trend"));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument()) {
            InputStream fontStream = getClass().getResourceAsStream(
                "/fonts/NotoSansTamil-Regular.ttf");
            if (fontStream == null) {
                throw new IllegalStateException("The bundled AuraLife report font is missing.");
            }
            PDFont font;
            try (fontStream) {
                font = PDType0Font.load(document, fontStream);
            }
            PdfWriter writer = new PdfWriter(document, font);
            writer.line("AuraLife", 20, true);
            writer.line(tamil ? "முன் மற்றும் பின் ஒப்பீடு" : "BEFORE & AFTER COMPARISON",
                14, true);
            writer.line(label(tamil, "Generated", "உருவாக்கிய தேதி") + ": "
                + OffsetDateTime.now(IndiaTime.ZONE), 9, false);
            writer.line(label(tamil, "Customer", "வாடிக்கையாளர்") + ": "
                + value(caseData.get("customerName")), 10, true);
            writer.line(label(tamil, "Customer ID", "வாடிக்கையாளர் அடையாள எண்") + ": "
                + value(caseData.get("customerId")), 9, false);
            writer.line(label(tamil, "Case / Episode", "வழக்கு / நிகழ்வு") + ": "
                + value(caseData.get("caseRef")) + " · " + value(caseData.get("title")), 9, false);
            writer.line(label(tamil, "Primary concern", "முதன்மை கவலை") + ": "
                + value(caseData.get("primaryConcern")), 9, false);
            appendInitialAssessment(writer, initialPayload, tamil);
            writer.line(label(tamil, "Before assessment", "முன் மதிப்பீடு") + ": "
                + assessmentLabel(before), 10, true);
            writer.line(label(tamil, "After assessment", "பின் மதிப்பீடு") + ": "
                + assessmentLabel(after), 10, true);
            writer.line(label(tamil, "Metric comparison", "அளவீட்டு ஒப்பீடு"), 12, true);
            if (metrics.isEmpty()) {
                writer.line(tamil ? "ஒப்பிடக்கூடிய அளவீடுகள் எதுவும் பதிவு செய்யப்படவில்லை."
                    : "No comparable scored metrics are recorded.", 9, false);
            }
            for (Map<String, Object> metric : metrics) {
                writer.line(value(metric.get("label")) + " | "
                    + label(tamil, "Before", "முன்") + ": " + printable(metric.get("beforeValue"))
                    + " | " + label(tamil, "After", "பின்") + ": "
                    + printable(metric.get("afterValue")) + " | "
                    + label(tamil, "Difference", "வித்தியாசம்") + ": "
                    + printable(metric.get("difference")) + " | " + statusLabel(metric, tamil), 9, false);
                writer.line(label(tamil, "Scale / definition", "அளவுகோல் / விளக்கம்") + ": "
                    + scaleDescription(metric, tamil), 8, false);
                writer.line(chart(metric, tamil), 8, false);
            }
            writer.line(label(tamil, "Session-wise progress trend", "அமர்வு வாரியான முன்னேற்றப் போக்கு"),
                12, true);
            if (trend.isEmpty()) {
                writer.line(tamil ? "அமர்வு மதிப்பீட்டு அளவீடுகள் எதுவும் பதிவு செய்யப்படவில்லை."
                    : "No session assessment measurements are recorded.", 9, false);
            }
            for (Map<String, Object> point : trend) {
                writer.line(value(point.get("label")) + " | "
                    + label(tamil, "Session", "அமர்வு") + " "
                    + value(point.get("sessionNumber")) + ": "
                    + printable(point.get("value")) + " | "
                    + label(tamil, "Scale", "அளவுகோல்") + ": "
                    + printableScale(point.get("scale")), 9, false);
            }
            appendFeedback(writer, before, after, tamil);
            if (!customerView) appendObservations(writer, before, after, initialPayload, tamil);
            Map<String, Object> approval = mapValue(data.get("finalReportApproval"));
            if (Boolean.TRUE.equals(approval.get("approved"))) {
                writer.line(label(tamil, "Final report approved by", "இறுதி அறிக்கையை அங்கீகரித்தவர்")
                    + ": " + value(approval.get("approvedBy")), 9, false);
                writer.line(label(tamil, "Approval date", "அங்கீகார தேதி") + ": "
                    + value(approval.get("approvedAt")), 9, false);
            }
            writer.line(label(tamil, "Practitioner", "பயிற்சியாளர்") + ": "
                + practitioner, 9, false);
            writer.line(tamil
                ? "இவை பதிவு செய்யப்பட்ட நலன் சார்ந்த தகவல்கள் மட்டுமே; மருத்துவ மீட்பு அல்லது சிகிச்சை விளைவுக்கான ஆதாரம் அல்ல."
                : "These are recorded wellness reports only, not proof of medical recovery or treatment effectiveness.",
                8, false);
            writer.finish();
            document.save(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("The comparison report could not be generated.", ex);
        }
    }

    private void appendFeedback(PdfWriter writer, Map<String, Object> before,
        Map<String, Object> after, boolean tamil) throws IOException {
        writer.line(label(tamil, "Customer feedback", "வாடிக்கையாளர் கருத்து"), 12, true);
        writer.line(label(tamil, "Initial experience", "தொடக்க அனுபவம்") + ": "
            + feedback(before, "customerExperience"), 9, false);
        writer.line(label(tamil, "Initial feedback", "தொடக்க கருத்து") + ": "
            + feedback(before, "customerFeedback"), 9, false);
        writer.line(label(tamil, "Current experience", "தற்போதைய அனுபவம்") + ": "
            + feedback(after, "customerExperience"), 9, false);
        writer.line(label(tamil, "Current feedback", "தற்போதைய கருத்து") + ": "
            + feedback(after, "customerFeedback"), 9, false);
        writer.line(label(tamil, "Customer satisfaction", "வாடிக்கையாளர் திருப்தி") + ": "
            + feedback(after, "customerSatisfaction"), 9, false);
        writer.line(label(tamil, "Self-reported changes", "சுயமாக தெரிவித்த மாற்றங்கள்") + ": "
            + feedback(after, "selfReportedChanges"), 9, false);
        writer.line(label(tamil, "Additional comments", "கூடுதல் கருத்துகள்") + ": "
            + feedback(after, "additionalComments"), 9, false);
    }

    private void appendInitialAssessment(PdfWriter writer, Map<String, Object> payload,
        boolean tamil) throws IOException {
        writer.line(label(tamil, "Initial assessment details", "தொடக்க மதிப்பீட்டு விவரங்கள்"),
            12, true);
        writer.line(label(tamil, "Reported symptoms", "தெரிவித்த அறிகுறிகள்") + ": "
            + value(payload.get("reportedSymptoms")), 9, false);
        writer.line(label(tamil, "Problem duration", "பிரச்சினையின் காலம்") + ": "
            + value(payload.get("problemDuration")), 9, false);
        writer.line(label(tamil, "Relevant personal history", "தொடர்புடைய தனிப்பட்ட வரலாறு") + ": "
            + value(payload.get("personalHistory")), 9, false);
        writer.line(label(tamil, "Previous treatments", "முந்தைய சிகிச்சைகள்") + ": "
            + value(payload.get("previousTreatments")), 9, false);
        writer.line(label(tamil, "Customer expectations", "வாடிக்கையாளர் எதிர்பார்ப்புகள்") + ": "
            + value(payload.get("clientExpectations")), 9, false);
    }

    private void appendObservations(PdfWriter writer, Map<String, Object> before,
        Map<String, Object> after, Map<String, Object> initialPayload,
        boolean tamil) throws IOException {
        writer.line(label(tamil, "Healer observations", "குணப்படுத்துநர் கவனிப்புகள்"), 12, true);
        writer.line(label(tamil, "Initial practitioner observation", "தொடக்க பயிற்சியாளர் கவனிப்பு")
            + ": " + firstText(initialPayload.get("initialPractitionerObservations"),
                before.get("healerObservations")), 9, false);
        writer.line(label(tamil, "Latest observation", "சமீபத்திய கவனிப்பு") + ": "
            + feedback(after, "healerObservations"), 9, false);
        writer.line(label(tamil, "Practitioner remarks", "பயிற்சியாளர் குறிப்புகள்") + ": "
            + feedback(after, "practitionerRemarks"), 9, false);
    }

    private static Map<String, Map<String, Object>> metricsByKey(
        List<Map<String, Object>> metrics) {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (Map<String, Object> metric : metrics) {
            String key = text(metric.get("metricKey"));
            if (!key.isBlank()) result.putIfAbsent(key, metric);
        }
        return result;
    }

    private static List<Map<String, Object>> metricList(Map<String, Object> assessment) {
        if (assessment == null) return List.of();
        Object value = assessment.get("measurements");
        if (value == null) value = payload(assessment.get("payload")).get("measurements");
        return measurementList(value);
    }

    private static List<Map<String, Object>> measurementList(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : list) {
            Map<String, Object> metric = mapValue(item);
            if (!metric.isEmpty()) result.add(metric);
        }
        return result;
    }

    private static boolean hasScale(Object scale) {
        if (!(scale instanceof Map<?, ?> map)) return false;
        Number minimum = number(map.get("min"));
        Number maximum = number(map.get("max"));
        return minimum != null && maximum != null
            && maximum.doubleValue() > minimum.doubleValue();
    }

    private static boolean withinScale(Number value, Object scale) {
        if (value == null || !(scale instanceof Map<?, ?> map)) return false;
        Number minimum = number(map.get("min"));
        Number maximum = number(map.get("max"));
        return minimum != null && maximum != null
            && value.doubleValue() >= minimum.doubleValue()
            && value.doubleValue() <= maximum.doubleValue();
    }

    private static Number number(Object value) {
        if (value instanceof Number number) {
            return Double.isFinite(number.doubleValue()) ? number : null;
        }
        if (value instanceof String text) {
            try {
                double parsed = Double.parseDouble(text);
                return Double.isFinite(parsed) ? parsed : null;
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static boolean hasText(Object value) {
        return value != null && !text(value).isBlank();
    }

    private static OffsetDateTime dateValue(Object value) {
        if (value instanceof OffsetDateTime date) return date;
        if (value instanceof LocalDate date) return date.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        return null;
    }

    private static Map<String, Object> mapValue(Object value) {
        if (!(value instanceof Map<?, ?> map)) return new LinkedHashMap<>();
        Map<String, Object> result = new LinkedHashMap<>();
        map.forEach((key, item) -> result.put(String.valueOf(key), item));
        return result;
    }

    private static List<Map<String, Object>> mapList(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        return list.stream().map(BeforeAfterComparisonService::mapValue).toList();
    }

    private Map<String, Object> parsePayload(String value) {
        if (!StringUtils.hasText(value)) return Map.of();
        try {
            return mapper.readValue(value, new TypeReference<Map<String, Object>>() {});
        } catch (JacksonException ex) {
            throw new IllegalStateException("Stored assessment payload is invalid.", ex);
        }
    }

    private static Map<String, Object> payload(Object value) {
        return mapValue(value);
    }

    private static Map<String, Object> chooseAssessmentFallback(
        Map<String, Object> assessment) {
        return assessment == null ? Map.of() : assessment;
    }

    private static String assessmentLabel(Map<String, Object> assessment) {
        if (assessment.isEmpty()) return "Not available";
        return value(assessment.get("label")) + " · "
            + value(assessment.get("assessmentDate"));
    }

    private static String feedback(Map<String, Object> assessment, String key) {
        return value(chooseAssessmentFallback(assessment).get(key));
    }

    private static String firstText(Object first, Object second) {
        return StringUtils.hasText(text(first)) ? text(first) : value(second);
    }

    private static String value(Object value) {
        return value == null || text(value).isBlank() ? "—" : text(value);
    }

    private static String printable(Object value) {
        Number number = number(value);
        return number == null ? value == null ? "—" : text(value)
            : BigDecimal.valueOf(number.doubleValue()).stripTrailingZeros().toPlainString();
    }

    private static String statusLabel(Map<String, Object> metric, boolean tamil) {
        String status = text(metric.get("status"));
        return switch (status) {
            case "IMPROVEMENT" -> tamil ? "முன்னேற்றம்" : "Improvement";
            case "NO_CHANGE" -> tamil ? "மாற்றமில்லை" : "No change";
            case "DETERIORATION" -> tamil ? "மோசமடைதல்" : "Deterioration";
            default -> tamil ? "போதிய தகவல் இல்லை" : "Insufficient data";
        };
    }

    private static String scaleDescription(Map<String, Object> metric, boolean tamil) {
        Object scale = metric.get("scale");
        String direction = LOWER_IS_BETTER.equals(metric.get("direction"))
            ? label(tamil, "Lower is better", "குறைந்த மதிப்பு சிறந்தது")
            : HIGHER_IS_BETTER.equals(metric.get("direction"))
                ? label(tamil, "Higher is better", "அதிக மதிப்பு சிறந்தது")
                : label(tamil, "Direction not recorded", "திசை பதிவு செய்யப்படவில்லை");
        String scaleText = label(tamil, "Recorded scale", "பதிவான அளவுகோல்")
            + ": " + printableScale(scale);
        String definition = value(metric.get("definition"));
        if (!"—".equals(definition)) scaleText += " | " + definition;
        else scaleText += " | " + label(tamil, "Definition not recorded", "விளக்கம் பதிவு செய்யப்படவில்லை");
        return scaleText + " | " + direction;
    }

    private static String printableScale(Object scale) {
        if (scale instanceof Map<?, ?> map) {
            Object label = map.get("label");
            if (label != null) return text(label);
            return printable(map.get("min")) + " to " + printable(map.get("max"));
        }
        return "Unavailable";
    }

    private static String chart(Map<String, Object> metric, boolean tamil) {
        Object scale = metric.get("scale");
        if (!(scale instanceof Map<?, ?> details)) return "Before: — | After: —";
        Number min = number(details.get("min"));
        Number max = number(details.get("max"));
        Number before = number(metric.get("beforeValue"));
        Number after = number(metric.get("afterValue"));
        if (min == null || max == null || before == null || after == null
            || max.doubleValue() <= min.doubleValue()) {
            return label(tamil, "Before", "முன்") + ": " + printable(before)
                + " | " + label(tamil, "After", "பின்") + ": " + printable(after);
        }
        return label(tamil, "Before", "முன்") + " "
            + bar(before.doubleValue(), min.doubleValue(), max.doubleValue())
            + " " + printable(before) + "   " + label(tamil, "After", "பின்") + " "
            + bar(after.doubleValue(), min.doubleValue(), max.doubleValue()) + " "
            + printable(after);
    }

    private static boolean scalesCompatible(Object first, Object second) {
        if (!(first instanceof Map<?, ?> firstMap)
            || !(second instanceof Map<?, ?> secondMap)
            || !hasScale(first) || !hasScale(second)) return false;
        if (number(firstMap.get("min")).doubleValue() != number(secondMap.get("min")).doubleValue()
            || number(firstMap.get("max")).doubleValue() != number(secondMap.get("max")).doubleValue()) {
            return false;
        }
        Map<?, ?> smaller = firstMap.size() <= secondMap.size() ? firstMap : secondMap;
        Map<?, ?> larger = smaller == firstMap ? secondMap : firstMap;
        if (smaller.size() != larger.size()) return false;
        for (Map.Entry<?, ?> entry : smaller.entrySet()) {
            Object left = entry.getValue();
            Object right = larger.get(entry.getKey());
            Number leftNumber = number(left);
            Number rightNumber = number(right);
            if (leftNumber != null && rightNumber != null) {
                if (leftNumber.doubleValue() != rightNumber.doubleValue()) return false;
            } else if (!Objects.deepEquals(left, right)) {
                return false;
            }
        }
        return true;
    }

    private static String bar(double value, double min, double max) {
        int filled = (int) Math.round(Math.max(0, Math.min(1,
            (value - min) / (max - min))) * 12);
        return "[" + "#".repeat(filled) + " ".repeat(12 - filled) + "]";
    }

    private static String label(boolean tamil, String english, String tamilText) {
        return tamil ? tamilText : english;
    }

    private static ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    private static final class PdfWriter {
        private final PDDocument document;
        private final PDFont font;
        private PDPage page;
        private PDPageContentStream content;
        private float y;

        private PdfWriter(PDDocument document, PDFont font) throws IOException {
            this.document = document;
            this.font = font;
            newPage();
        }

        private void line(String text, int size, boolean bold) throws IOException {
            String safe = text == null ? "" : text;
            for (String paragraph : safe.split("\\R", -1)) {
                StringBuilder current = new StringBuilder();
                for (String word : paragraph.split(" ")) {
                    String candidate = current.isEmpty() ? word : current + " " + word;
                    if (!current.isEmpty()
                        && font.getStringWidth(candidate) * size / 1000f > 510) {
                        writeLine(current.toString(), size, bold);
                        current.setLength(0);
                    }
                    if (current.isEmpty() && font.getStringWidth(word) * size / 1000f > 510) {
                        for (int index = 0; index < word.length(); index++) {
                            String next = current.toString() + word.charAt(index);
                            if (!current.isEmpty()
                                && font.getStringWidth(next) * size / 1000f > 510) {
                                writeLine(current.toString(), size, bold);
                                current.setLength(0);
                            }
                            current.append(word.charAt(index));
                        }
                    } else {
                        if (!current.isEmpty()) current.append(' ');
                        current.append(word);
                    }
                }
                if (!current.isEmpty()) writeLine(current.toString(), size, bold);
                else writeLine("", size, bold);
            }
        }

        private void writeLine(String text, int size, boolean bold) throws IOException {
            if (y < 58) newPage();
            content.beginText();
            content.setFont(font, size);
            content.newLineAtOffset(42, y);
            content.showText(text);
            content.endText();
            y -= bold ? size + 8 : size + 6;
        }

        private void newPage() throws IOException {
            if (content != null) content.close();
            page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            content = new PDPageContentStream(document, page);
            y = PDRectangle.A4.getHeight() - 48;
        }

        private void finish() throws IOException {
            if (content != null) content.close();
        }
    }
}
