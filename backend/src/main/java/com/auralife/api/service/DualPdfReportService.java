package com.auralife.api.service;

import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.auralife.api.exception.ApiException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class DualPdfReportService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final ClinicalDocumentationService clinical;
    private final EncryptedHealerNoteService encryptedNotes;
    private final AuditTrailService audit;
    private final DualPdfReportRenderer renderer;
    private final PdfVersionHistoryService pdfVersions;
    private final RecordLifecycleService lifecycle;

    public DualPdfReportService(JdbcTemplate jdbc, ObjectMapper mapper,
        ClinicalDocumentationService clinical,
        EncryptedHealerNoteService encryptedNotes,
        AuditTrailService audit, DualPdfReportRenderer renderer,
        PdfVersionHistoryService pdfVersions, RecordLifecycleService lifecycle) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.clinical = clinical;
        this.encryptedNotes = encryptedNotes;
        this.audit = audit;
        this.renderer = renderer;
        this.pdfVersions = pdfVersions;
        this.lifecycle = lifecycle;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> cases(String role, UUID actorId) {
        requireRole(actorId, role);
        String sql;
        Object[] args;
        if ("HEALER".equals(role)) {
            sql = """
                SELECT ce.id,ce.case_ref,ce.title,ce.status,ce.start_date,
                       c.id AS customer_id,c.full_name AS customer_name
                FROM auralife.case_episodes ce
                JOIN auralife.customers c ON c.id=ce.customer_id
                JOIN auralife.case_assignment_history cah ON cah.case_episode_id=ce.id
                JOIN auralife.healers h ON h.id=cah.healer_id
                WHERE h.user_id=? AND cah.unassigned_at IS NULL
                ORDER BY ce.updated_at DESC,ce.case_ref
                """;
            args = new Object[] { actorId };
        } else if ("CUSTOMER".equals(role)) {
            sql = """
                SELECT ce.id,ce.case_ref,ce.title,ce.status,ce.start_date,
                       c.id AS customer_id,c.full_name AS customer_name
                FROM auralife.case_episodes ce
                JOIN auralife.customers c ON c.id=ce.customer_id
                WHERE c.user_id=?
                ORDER BY ce.updated_at DESC,ce.case_ref
                """;
            args = new Object[] { actorId };
        } else {
            sql = """
                SELECT ce.id,ce.case_ref,ce.title,ce.status,ce.start_date,
                       c.id AS customer_id,c.full_name AS customer_name
                FROM auralife.case_episodes ce
                JOIN auralife.customers c ON c.id=ce.customer_id
                ORDER BY ce.updated_at DESC,ce.case_ref
                """;
            args = new Object[0];
        }
        return jdbc.query(sql, (rs, row) -> caseRow(rs), args);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> status(String role, UUID actorId, UUID caseId) {
        requireRole(actorId, role);
        requireCaseAccess(role, actorId, caseId);
        Map<String, Object> detail = clinical.reportSource(caseId);
        Map<String, Object> caseData = map(detail.get("case"));
        List<Map<String, Object>> versions = reportVersions(caseId,
            "CUSTOMER".equals(role) ? "CUSTOMER" : null,
            "CUSTOMER".equals(role));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("case", caseData);
        result.put("customerReport", latest(versions, "CUSTOMER"));
        if (!"CUSTOMER".equals(role)) {
            Map<String, Object> internalReport = latest(versions, "INTERNAL");
            if (internalReport != null) {
                Map<String, Object> lifecycleDetail = lifecycle.detailIfExists(
                    "HEALER_PERFORMANCE_REPORT", (UUID) internalReport.get("reportId"));
                if (lifecycleDetail != null) internalReport.put("lifecycle", lifecycleDetail);
            }
            result.put("internalReport", internalReport);
        }
        result.put("versions", versions);
        return result;
    }

    @Transactional
    public Map<String, Object> generate(String role, UUID actorId, UUID caseId,
        String reportType) {
        requireRole(actorId, role);
        requireCaseAccess(role, actorId, caseId);
        if (!List.of("HEALER", "LEAD_PRACTITIONER", "ADMIN").contains(role)) {
            throw forbidden("DUAL_REPORT_ROLE_NOT_ALLOWED",
                "This role cannot generate a dual PDF report.");
        }
        String type = reportType(reportType);
        Map<String, Object> source = buildSource(caseId);
        String fingerprint = fingerprint(source);
        Map<String, Object> latest = latestReport(caseId, type);
        if (latest != null && fingerprint.equals(latest.get("sourceFingerprint"))) {
            return metadata(latest);
        }

        int version = jdbc.queryForObject("""
            SELECT COALESCE(MAX(version_number), 0) + 1
            FROM auralife.dual_pdf_reports
            WHERE case_episode_id=? AND report_type=?
            """, Integer.class, caseId, type);
        OffsetDateTime generatedAt = OffsetDateTime.now();
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("documentVersion", "v" + version);
        metadata.put("generatedAt", generatedAt);
        metadata.put("status", "DRAFT");
        metadata.put("generatedByEmail", userEmail(actorId));
        metadata.put("submittedByEmail", null);
        metadata.put("reviewedByEmail", null);
        metadata.put("approvedByEmail", null);
        metadata.put("reviewedAt", null);
        metadata.put("approvedAt", null);
        metadata.put("reviewComments", null);
        byte[] pdf = "CUSTOMER".equals(type)
            ? renderer.renderCustomer(source, metadata)
            : renderer.renderInternal(source, metadata);
        List<String> sourceDocumentIds = sourceDocumentIds(source);
        UUID reportId = jdbc.queryForObject("""
            INSERT INTO auralife.dual_pdf_reports(
                case_episode_id,report_type,version_number,status,source_fingerprint,
                source_document_ids,pdf_data,pdf_sha256,generated_by,generated_at,
                created_at,updated_at)
            VALUES (?, ?, ?, 'DRAFT', ?, ?::jsonb, ?, ?, ?, ?, now(), now())
            RETURNING id
            """, UUID.class, caseId, type, version, fingerprint,
            json(sourceDocumentIds), pdf, sha256(pdf), actorId, generatedAt);
        if ("INTERNAL".equals(type)) {
            lifecycle.saveDraft("HEALER_PERFORMANCE_REPORT", reportId, actorId,
                lifecyclePayload(caseId, reportId, type, version, fingerprint,
                    sourceDocumentIds), "Internal practitioner report generated.");
        }
        pdfVersions.createForDualPdf(reportId, actorId, pdf, fingerprint,
            sourceDocumentIds);
        audit.record(actorId, "DUAL_PDF_REPORT_GENERATED", "DUAL_PDF_REPORT",
            reportId, Map.of(), Map.of("caseId", caseId, "reportType", type,
                "version", version), null, "SUCCESS", null, null, null);
        return metadata(reportMetadata(reportId));
    }

    @Transactional
    public Map<String, Object> submit(String role, UUID actorId, UUID caseId,
        UUID reportId, String reportType) {
        requireRole(actorId, role);
        requireCaseAccess(role, actorId, caseId);
        if (!"HEALER".equals(role)) {
            throw forbidden("DUAL_REPORT_SUBMISSION_NOT_ALLOWED",
                "Only the assigned healer can submit a report.");
        }
        Map<String, Object> report = requireReportForUpdate(caseId, reportId);
        if (!reportType(reportType).equals(report.get("reportType"))) {
            throw bad("DUAL_REPORT_TYPE_MISMATCH",
                "The report type does not match the requested report version.");
        }
        if (!"DRAFT".equals(report.get("status"))) {
            throw conflict("DUAL_REPORT_NOT_DRAFT",
                "Only a draft report can be submitted.");
        }
        int updated = jdbc.update("""
            UPDATE auralife.dual_pdf_reports
            SET status='PENDING_REVIEW',submitted_by=?,submitted_at=now(),updated_at=now()
            WHERE id=? AND case_episode_id=? AND status='DRAFT'
            """, actorId, reportId, caseId);
        if (updated != 1) throw conflict("DUAL_REPORT_TRANSITION_CONFLICT",
            "The report changed while it was being submitted.");
        if ("INTERNAL".equals(report.get("reportType"))) {
            lifecycle.submit("HEALER_PERFORMANCE_REPORT", reportId, actorId, null, null);
        }
        audit.record(actorId, "DUAL_PDF_REPORT_SUBMITTED", "DUAL_PDF_REPORT",
            reportId, Map.of("status", "DRAFT"),
            Map.of("status", "PENDING_REVIEW", "caseId", caseId),
            null, "SUCCESS", null, null, null);
        return metadata(reportMetadata(reportId));
    }

    @Transactional
    public Map<String, Object> review(String role, UUID actorId, UUID caseId,
        UUID reportId, String reportType, String comment) {
        requireRole(actorId, role);
        requireCaseAccess(role, actorId, caseId);
        if (!"LEAD_PRACTITIONER".equals(role)) {
            throw forbidden("DUAL_REPORT_REVIEW_NOT_ALLOWED",
                "Only a Lead Practitioner can review a report.");
        }
        Map<String, Object> report = requireReportForUpdate(caseId, reportId);
        if (!reportType(reportType).equals(report.get("reportType"))) {
            throw bad("DUAL_REPORT_TYPE_MISMATCH",
                "The report type does not match the requested report version.");
        }
        String status = value(report.get("status"), "");
        boolean valid = "PENDING_REVIEW".equals(status);
        if (!valid) {
            throw conflict("DUAL_REPORT_NOT_SUBMITTED",
                "This report is not ready for Lead Practitioner review.");
        }
        int updated = jdbc.update("""
            UPDATE auralife.dual_pdf_reports
            SET status='IN_REVIEW',reviewed_by=?,reviewed_at=now(),
                review_comments=COALESCE(?,review_comments),updated_at=now()
            WHERE id=? AND case_episode_id=? AND status=?
            """, actorId, normalizeComment(comment), reportId, caseId, status);
        if (updated != 1) throw conflict("DUAL_REPORT_TRANSITION_CONFLICT",
            "The report changed while it was being reviewed.");
        if ("CUSTOMER".equals(reportType)) {
            pdfVersions.setDualPdfCustomerVisibility(caseId, reportType, true);
        }
        audit.record(actorId, "DUAL_PDF_REPORT_REVIEWED", "DUAL_PDF_REPORT",
            reportId, Map.of("status", status),
            Map.of("status", "IN_REVIEW", "caseId", caseId),
            normalizeComment(comment), "SUCCESS", null, null, null);
        return metadata(reportMetadata(reportId));
    }

    @Transactional
    public Map<String, Object> approve(String role, UUID actorId, UUID caseId,
        UUID reportId, String reportType, String comment) {
        requireRole(actorId, role);
        requireCaseAccess(role, actorId, caseId);
        if (!"LEAD_PRACTITIONER".equals(role)) {
            throw forbidden("DUAL_REPORT_APPROVAL_NOT_ALLOWED",
                "Only a Lead Practitioner can approve a report.");
        }
        Map<String, Object> report = requireReportForUpdate(caseId, reportId);
        if (!reportType(reportType).equals(report.get("reportType"))) {
            throw bad("DUAL_REPORT_TYPE_MISMATCH",
                "The report type does not match the requested report version.");
        }
        if (!"IN_REVIEW".equals(report.get("status"))) {
            throw conflict("DUAL_REPORT_NOT_IN_REVIEW",
                "Only a report in Lead Practitioner review can be approved.");
        }
        int updated = jdbc.update("""
            UPDATE auralife.dual_pdf_reports
            SET status='APPROVED',approved_by=?,approved_at=now(),
                review_comments=COALESCE(?,review_comments),updated_at=now()
            WHERE id=? AND case_episode_id=? AND status='IN_REVIEW'
            """, actorId, normalizeComment(comment), reportId, caseId);
        if (updated != 1) throw conflict("DUAL_REPORT_TRANSITION_CONFLICT",
            "The report changed while it was being approved.");
        if ("INTERNAL".equals(report.get("reportType"))) {
            lifecycle.lock("HEALER_PERFORMANCE_REPORT", reportId, actorId,
                normalizeComment(comment));
        }
        audit.record(actorId, "DUAL_PDF_REPORT_APPROVED", "DUAL_PDF_REPORT",
            reportId, Map.of("status", "IN_REVIEW"),
            Map.of("status", "APPROVED", "caseId", caseId),
            normalizeComment(comment), "SUCCESS", null, null, null);
        return metadata(reportMetadata(reportId));
    }

    @Transactional
    public Map<String, Object> returnForCorrection(String role, UUID actorId, UUID caseId,
        UUID reportId, String reportType, String reason) {
        requireRole(actorId, role);
        requireCaseAccess(role, actorId, caseId);
        if (!"LEAD_PRACTITIONER".equals(role)) {
            throw forbidden("DUAL_REPORT_REVIEW_NOT_ALLOWED",
                "Only a Lead Practitioner can return a report for correction.");
        }
        if (!"INTERNAL".equals(reportType(reportType))) {
            throw bad("DUAL_REPORT_RETURN_NOT_ALLOWED",
                "Only internal practitioner reports can be returned for correction.");
        }
        if (reason == null || reason.isBlank()) {
            throw bad("RETURN_REASON_REQUIRED",
                "A reason is required when returning a report for correction.");
        }
        Map<String, Object> report = requireReportForUpdate(caseId, reportId);
        if (!"INTERNAL".equals(report.get("reportType"))
            || !List.of("PENDING_REVIEW", "IN_REVIEW").contains(report.get("status"))) {
            throw conflict("DUAL_REPORT_NOT_SUBMITTED",
                "Only a submitted internal report can be returned for correction.");
        }
        int updated = jdbc.update("""
            UPDATE auralife.dual_pdf_reports
            SET status='DRAFT',review_comments=?,updated_at=now()
            WHERE id=? AND case_episode_id=? AND status IN ('PENDING_REVIEW','IN_REVIEW')
            """, reason.trim(), reportId, caseId);
        if (updated != 1) throw conflict("DUAL_REPORT_TRANSITION_CONFLICT",
            "The report changed while it was being returned.");
        lifecycle.returnForCorrection("HEALER_PERFORMANCE_REPORT", reportId, actorId,
            reason.trim(), reason.trim());
        audit.record(actorId, "DUAL_PDF_REPORT_RETURNED", "DUAL_PDF_REPORT",
            reportId, Map.of("status", report.get("status")),
            Map.of("status", "DRAFT", "caseId", caseId),
            reason.trim(), "SUCCESS", null, null, null);
        return metadata(reportMetadata(reportId));
    }

    @Transactional(readOnly = true)
    public byte[] pdf(String role, UUID actorId, UUID caseId, UUID reportId,
        String reportType, String action) {
        requireRole(actorId, role);
        requireCaseAccess(role, actorId, caseId);
        Map<String, Object> report = requireReport(caseId, reportId);
        if (!reportType(reportType).equals(report.get("reportType"))) {
            throw bad("DUAL_REPORT_TYPE_MISMATCH",
                "The report type does not match the requested report version.");
        }
        if ("CUSTOMER".equals(role)
            && (!"CUSTOMER".equals(report.get("reportType"))
            || !"APPROVED".equals(report.get("status")))) {
            throw forbidden("CUSTOMER_REPORT_NOT_APPROVED",
                "Only an approved customer-facing report can be accessed.");
        }
        byte[] pdf = (byte[]) report.get("pdfData");
        audit.record(actorId, "PREVIEW".equals(action)
                ? "DUAL_PDF_REPORT_PREVIEWED" : "DUAL_PDF_REPORT_DOWNLOADED",
            "DUAL_PDF_REPORT", reportId, Map.of(),
            Map.of("caseId", caseId, "reportType", report.get("reportType")),
            null, "SUCCESS", null, null, null);
        return pdf;
    }

    @Transactional(readOnly = true)
    public byte[] customerPdf(UUID actorId, UUID caseId, String action) {
        requireRole(actorId, "CUSTOMER");
        requireCaseAccess("CUSTOMER", actorId, caseId);
        Map<String, Object> report = jdbc.query("""
            SELECT id,case_episode_id,report_type,version_number,status,
                   source_fingerprint,pdf_data,pdf_sha256,generated_by,submitted_by,
                   reviewed_by,approved_by,review_comments,generated_at,submitted_at,
                   reviewed_at,approved_at,created_at,updated_at
            FROM auralife.dual_pdf_reports
            WHERE case_episode_id=? AND report_type='CUSTOMER' AND status='APPROVED'
            ORDER BY version_number DESC LIMIT 1
            """, (rs, row) -> reportRow(rs), caseId)
            .stream().findFirst()
            .orElseThrow(() -> bad("APPROVED_CUSTOMER_REPORT_NOT_FOUND",
                "No approved customer-facing report is available for this case."));
        UUID reportId = (UUID) report.get("id");
        audit.record(actorId, "PREVIEW".equals(action)
                ? "DUAL_PDF_REPORT_PREVIEWED" : "DUAL_PDF_REPORT_DOWNLOADED",
            "DUAL_PDF_REPORT",
            reportId, Map.of(), Map.of("caseId", caseId, "reportType", "CUSTOMER"),
            null, "SUCCESS", null, null, null);
        return (byte[]) report.get("pdfData");
    }

    @Transactional(readOnly = true)
    public byte[] signedCustomerPdf(UUID actorId, UUID caseId, UUID reportId,
        Map<String, Object> signatureMetadata) {
        requireRole(actorId, "CUSTOMER");
        requireCaseAccess("CUSTOMER", actorId, caseId);
        Map<String, Object> report = requireReport(caseId, reportId);
        if (!"CUSTOMER".equals(report.get("reportType"))
            || !"APPROVED".equals(report.get("status"))) {
            throw forbidden("CUSTOMER_REPORT_NOT_APPROVED",
                "Only an approved customer-facing report can be signed.");
        }
        Map<String, Object> source = buildSource(caseId);
        Map<String, Object> metadata = metadata(reportMetadata(reportId));
        metadata.put("signature", signatureMetadata);
        return renderer.renderCustomer(source, metadata);
    }

    private Map<String, Object> buildSource(UUID caseId) {
        Map<String, Object> detail = clinical.reportSource(caseId);
        Map<String, Object> assessment = approvedRecord(detail.get("assessment"));
        Map<String, Object> progress = approvedRecord(detail.get("progress"));
        List<Map<String, Object>> sessionRecords = list(detail.get("sessions")).stream()
            .filter(item -> "APPROVED".equals(item.get("status")))
            .toList();
        if (assessment.isEmpty() && progress.isEmpty() && sessionRecords.isEmpty()) {
            throw bad("APPROVED_DOCUMENTATION_REQUIRED",
                "Approved clinical documentation is required before generating a report.");
        }
        Map<String, Object> source = new LinkedHashMap<>();
        source.put("case", detail.get("case"));
        source.put("assessment", assessment);
        source.put("progress", progress);
        source.put("sessions", sessionRecords);
        source.put("sessionOptions", detail.get("sessionOptions"));
        source.put("followUps", followUps(caseId));
        source.put("statusHistory", statusHistory(caseId));
        source.put("caseStatusHistory", caseStatusHistory(caseId));
        source.put("auditHistory", detail.get("auditHistory"));
        source.put("history", detail.get("history"));
        return source;
    }

    private List<Map<String, Object>> followUps(UUID caseId) {
        return jdbc.query("""
            SELECT id,follow_up_date,status,encrypted_payload,created_at,completed_at
            FROM auralife.healer_follow_ups
            WHERE case_episode_id=? ORDER BY follow_up_date,created_at
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("followUpDate", rs.getObject("follow_up_date", java.time.LocalDate.class));
                item.put("status", rs.getString("status"));
                item.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                item.put("completedAt", rs.getObject("completed_at", OffsetDateTime.class));
                item.putAll(encryptedNotes.decrypt(rs.getBytes("encrypted_payload")));
                return item;
            }, caseId);
    }

    private List<Map<String, Object>> statusHistory(UUID caseId) {
        return jdbc.query("""
            SELECT ash.previous_status,ash.new_status,ash.changed_at,
                   sch.reason
            FROM auralife.appointment_status_history ash
            JOIN auralife.appointments a ON a.id=ash.appointment_id
            LEFT JOIN LATERAL (
                SELECT reason FROM auralife.appointment_schedule_change_history
                WHERE appointment_id=a.id
                ORDER BY changed_at DESC LIMIT 1
            ) sch ON true
            WHERE a.case_episode_id=? ORDER BY ash.changed_at
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("previousStatus", rs.getString("previous_status"));
                item.put("newStatus", rs.getString("new_status"));
                item.put("changedAt", rs.getObject("changed_at", OffsetDateTime.class));
                item.put("reason", rs.getString("reason"));
                return item;
            }, caseId);
    }

    private List<Map<String, Object>> caseStatusHistory(UUID caseId) {
        return jdbc.query("""
            SELECT from_status,to_status,reason,changed_at
            FROM auralife.case_status_history
            WHERE case_episode_id=? ORDER BY changed_at
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("fromStatus", rs.getString("from_status"));
                item.put("toStatus", rs.getString("to_status"));
                item.put("reason", rs.getString("reason"));
                item.put("changedAt", rs.getObject("changed_at", OffsetDateTime.class));
                return item;
            }, caseId);
    }

    private List<String> sourceDocumentIds(Map<String, Object> source) {
        List<String> ids = new ArrayList<>();
        addId(ids, source.get("assessment"));
        addId(ids, source.get("progress"));
        for (Map<String, Object> item : list(source.get("sessions"))) {
            addId(ids, item);
        }
        return ids;
    }

    private void addId(List<String> ids, Object value) {
        if (value instanceof Map<?, ?> map && map.get("id") != null) {
            ids.add(map.get("id").toString());
        }
    }

    private List<Map<String, Object>> reportVersions(UUID caseId,
        String reportType, boolean approvedOnly) {
        StringBuilder sql = new StringBuilder("""
            SELECT r.id,r.case_episode_id,r.report_type,r.version_number,r.status,
                   r.source_fingerprint,r.pdf_sha256,r.generated_by,r.submitted_by,
                   r.reviewed_by,r.approved_by,r.review_comments,r.generated_at,
                   r.submitted_at,r.reviewed_at,r.approved_at,r.created_at,r.updated_at,
                   gu.email AS generated_by_email,su.email AS submitted_by_email,
                   ru.email AS reviewed_by_email,au.email AS approved_by_email
            FROM auralife.dual_pdf_reports r
            LEFT JOIN auralife.users gu ON gu.id=r.generated_by
            LEFT JOIN auralife.users su ON su.id=r.submitted_by
            LEFT JOIN auralife.users ru ON ru.id=r.reviewed_by
            LEFT JOIN auralife.users au ON au.id=r.approved_by
            WHERE r.case_episode_id=? 
            """);
        List<Object> args = new ArrayList<>();
        args.add(caseId);
        if (reportType != null) {
            sql.append(" AND r.report_type=? ");
            args.add(reportType);
        }
        if (approvedOnly) sql.append(" AND r.status='APPROVED' ");
        sql.append(" ORDER BY r.report_type,r.version_number DESC");
        return jdbc.query(sql.toString(), (rs, row) -> metadata(metadataRow(rs)),
            args.toArray());
    }

    private Map<String, Object> latestReport(UUID caseId, String reportType) {
        return jdbc.query("""
            SELECT id,case_episode_id,report_type,version_number,status,
                   source_fingerprint,pdf_data,pdf_sha256,generated_by,submitted_by,
                   reviewed_by,approved_by,review_comments,generated_at,submitted_at,
                   reviewed_at,approved_at,created_at,updated_at
            FROM auralife.dual_pdf_reports
            WHERE case_episode_id=? AND report_type=?
            ORDER BY version_number DESC LIMIT 1
            """, (rs, row) -> reportRow(rs), caseId, reportType)
            .stream().findFirst().orElse(null);
    }

    private Map<String, Object> requireReport(UUID caseId, UUID reportId) {
        return requireReport(caseId, reportId, false);
    }

    private Map<String, Object> requireReportForUpdate(UUID caseId, UUID reportId) {
        return requireReport(caseId, reportId, true);
    }

    private Map<String, Object> requireReport(UUID caseId, UUID reportId, boolean forUpdate) {
        String sql = """
            SELECT id,case_episode_id,report_type,version_number,status,
                   source_fingerprint,pdf_data,pdf_sha256,generated_by,submitted_by,
                   reviewed_by,approved_by,review_comments,generated_at,submitted_at,
                   reviewed_at,approved_at,created_at,updated_at
            FROM auralife.dual_pdf_reports
            WHERE id=? AND case_episode_id=?
            """ + (forUpdate ? " FOR UPDATE" : "");
        Map<String, Object> report = jdbc.query(sql, (rs, row) -> reportRow(rs), reportId, caseId)
            .stream().findFirst()
            .orElseThrow(() -> bad("DUAL_REPORT_NOT_FOUND",
                "The requested report version was not found."));
        return report;
    }

    private Map<String, Object> lifecyclePayload(UUID caseId, UUID reportId,
        String reportType, int version, String fingerprint, List<String> sourceDocumentIds) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("caseEpisodeId", caseId);
        payload.put("reportId", reportId);
        payload.put("reportType", reportType);
        payload.put("version", version);
        payload.put("sourceFingerprint", fingerprint);
        payload.put("sourceDocumentIds", sourceDocumentIds);
        return payload;
    }

    private Map<String, Object> reportMetadata(UUID reportId) {
        return jdbc.query("""
            SELECT r.id,r.case_episode_id,r.report_type,r.version_number,r.status,
                   r.source_fingerprint,r.pdf_sha256,r.generated_by,r.submitted_by,
                   r.reviewed_by,r.approved_by,r.review_comments,r.generated_at,
                   r.submitted_at,r.reviewed_at,r.approved_at,r.created_at,r.updated_at,
                   gu.email AS generated_by_email,su.email AS submitted_by_email,
                   ru.email AS reviewed_by_email,au.email AS approved_by_email
            FROM auralife.dual_pdf_reports r
            LEFT JOIN auralife.users gu ON gu.id=r.generated_by
            LEFT JOIN auralife.users su ON su.id=r.submitted_by
            LEFT JOIN auralife.users ru ON ru.id=r.reviewed_by
            LEFT JOIN auralife.users au ON au.id=r.approved_by
            WHERE r.id=?
            """, (rs, row) -> metadataRow(rs), reportId)
            .stream().findFirst()
            .orElseThrow(() -> bad("DUAL_REPORT_NOT_FOUND",
                "The requested report version was not found."));
    }

    private Map<String, Object> metadata(Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>(row);
        result.put("reportId", result.remove("id"));
        result.put("documentVersion", "v" + result.get("versionNumber"));
        result.remove("pdfData");
        result.remove("pdfSha256");
        result.remove("sourceFingerprint");
        return result;
    }

    private Map<String, Object> latest(List<Map<String, Object>> versions,
        String reportType) {
        return versions.stream()
            .filter(item -> reportType.equals(item.get("reportType")))
            .findFirst().orElse(null);
    }

    private Map<String, Object> reportRow(ResultSet rs) throws SQLException {
        Map<String, Object> row = metadataRow(rs);
        row.put("pdfData", rs.getBytes("pdf_data"));
        return row;
    }

    private Map<String, Object> metadataRow(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getObject("id", UUID.class));
        row.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
        row.put("reportType", rs.getString("report_type"));
        row.put("versionNumber", rs.getInt("version_number"));
        row.put("status", rs.getString("status"));
        row.put("sourceFingerprint", rs.getString("source_fingerprint"));
        row.put("pdfSha256", rs.getString("pdf_sha256"));
        row.put("generatedBy", rs.getObject("generated_by", UUID.class));
        row.put("submittedBy", rs.getObject("submitted_by", UUID.class));
        row.put("reviewedBy", rs.getObject("reviewed_by", UUID.class));
        row.put("approvedBy", rs.getObject("approved_by", UUID.class));
        row.put("reviewComments", rs.getString("review_comments"));
        row.put("generatedAt", rs.getObject("generated_at", OffsetDateTime.class));
        row.put("submittedAt", rs.getObject("submitted_at", OffsetDateTime.class));
        row.put("reviewedAt", rs.getObject("reviewed_at", OffsetDateTime.class));
        row.put("approvedAt", rs.getObject("approved_at", OffsetDateTime.class));
        row.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
        row.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
        try {
            row.put("generatedByEmail", rs.getString("generated_by_email"));
            row.put("submittedByEmail", rs.getString("submitted_by_email"));
            row.put("reviewedByEmail", rs.getString("reviewed_by_email"));
            row.put("approvedByEmail", rs.getString("approved_by_email"));
        } catch (SQLException ignored) {
            row.put("generatedByEmail", null);
            row.put("submittedByEmail", null);
            row.put("reviewedByEmail", null);
            row.put("approvedByEmail", null);
        }
        return row;
    }

    private Map<String, Object> caseRow(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("caseEpisodeId", rs.getObject("id", UUID.class));
        row.put("caseRef", rs.getString("case_ref"));
        row.put("caseTitle", rs.getString("title"));
        row.put("caseStatus", rs.getString("status"));
        row.put("startDate", rs.getObject("start_date"));
        row.put("customerId", rs.getObject("customer_id", UUID.class));
        row.put("customerName", rs.getString("customer_name"));
        return row;
    }

    private void requireRole(UUID actorId, String role) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.user_roles ur
            JOIN auralife.roles r ON r.id=ur.role_id
            WHERE ur.user_id=? AND r.code=?
            """, Integer.class, actorId, role);
        if (count == null || count == 0) {
            throw forbidden("DUAL_REPORT_ROLE_NOT_ALLOWED",
                "This login does not have the required reporting role.");
        }
    }

    private void requireCaseAccess(String role, UUID actorId, UUID caseId) {
        Integer count;
        if ("HEALER".equals(role)) {
            count = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.case_assignment_history cah
                JOIN auralife.healers h ON h.id=cah.healer_id
                WHERE cah.case_episode_id=? AND h.user_id=? AND cah.unassigned_at IS NULL
                """, Integer.class, caseId, actorId);
        } else if ("CUSTOMER".equals(role)) {
            count = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.case_episodes ce
                JOIN auralife.customers c ON c.id=ce.customer_id
                WHERE ce.id=? AND c.user_id=?
                """, Integer.class, caseId, actorId);
        } else {
            count = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.case_episodes WHERE id=?
                """, Integer.class, caseId);
        }
        if (count == null || count == 0) {
            throw forbidden("DUAL_REPORT_CASE_NOT_AUTHORIZED",
                "This case is not authorized for the current reporting role.");
        }
    }

    private Map<String, Object> approvedRecord(Object value) {
        Map<String, Object> record = map(value);
        return "APPROVED".equals(record.get("status")) ? record : Map.of();
    }

    private String reportType(String value) {
        String type = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!List.of("CUSTOMER", "INTERNAL").contains(type)) {
            throw bad("DUAL_REPORT_TYPE_INVALID",
                "Use CUSTOMER or INTERNAL for the report type.");
        }
        return type;
    }

    private String fingerprint(Map<String, Object> source) {
        try {
            Map<String, Object> fingerprintSource = new LinkedHashMap<>(source);
            fingerprintSource.remove("auditHistory");
            fingerprintSource.remove("history");
            return sha256(mapper.writeValueAsBytes(fingerprintSource));
        } catch (JacksonException ex) {
            throw new IllegalStateException("The report source could not be serialized.", ex);
        }
    }

    private String sha256(byte[] value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value);
            StringBuilder output = new StringBuilder();
            for (byte item : hash) output.append(String.format("%02x", item));
            return output.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("The report checksum could not be generated.", ex);
        }
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JacksonException ex) {
            throw new IllegalStateException("The report source IDs could not be serialized.", ex);
        }
    }

    private String userEmail(UUID actorId) {
        return jdbc.queryForObject("SELECT email FROM auralife.users WHERE id=?",
            String.class, actorId);
    }

    private String normalizeComment(String comment) {
        return comment == null || comment.isBlank() ? null : comment.trim();
    }

    private String value(Object value, String fallback) {
        return value == null || value.toString().isBlank() ? fallback : value.toString();
    }

    private Map<String, Object> map(Object value) {
        if (!(value instanceof Map<?, ?> source)) return Map.of();
        Map<String, Object> result = new LinkedHashMap<>();
        source.forEach((key, item) -> result.put(String.valueOf(key), item));
        return result;
    }

    private List<Map<String, Object>> list(Object value) {
        if (!(value instanceof List<?> source)) return List.of();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : source) {
            if (item instanceof Map<?, ?> map) result.add(map(map));
        }
        return result;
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
