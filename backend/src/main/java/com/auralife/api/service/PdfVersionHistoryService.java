package com.auralife.api.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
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
public class PdfVersionHistoryService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final AuditTrailService audit;

    public PdfVersionHistoryService(JdbcTemplate jdbc, ObjectMapper mapper,
        AuditTrailService audit) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.audit = audit;
    }

    @Transactional
    public Map<String, Object> createForCaseDocument(UUID sourceDocumentId,
        UUID actorId, byte[] pdf, String changeReason) {
        Map<String, Object> source = jdbc.query("""
            SELECT d.id,d.customer_id,d.case_episode_id,d.version_group_id,
                   d.version_number,d.file_name,d.content_type,d.document_date,
                   d.therapy_session_id,d.shared_with_customer,d.category,d.created_at
            FROM auralife.case_documents d
            WHERE d.id=? AND d.archived_at IS NULL
            """, (rs, row) -> caseDocumentRow(rs), sourceDocumentId)
            .stream().findFirst()
            .orElseThrow(() -> notFound("PDF_SOURCE_DOCUMENT_NOT_FOUND",
                "The source document was not found."));
        if (!"application/pdf".equalsIgnoreCase(String.valueOf(source.get("contentType")))) {
            return Map.of();
        }
        UUID documentId = (UUID) source.get("versionGroupId");
        String documentKey = caseDocumentKey(documentId);
        Map<String, Object> snapshot = new LinkedHashMap<>(source);
        snapshot.remove("contentType");
        snapshot.remove("sharedWithCustomer");
        return createVersion(documentKey, documentId, "CASE_DOCUMENT", sourceDocumentId,
            (UUID) source.get("customerId"), (UUID) source.get("caseEpisodeId"),
            caseDocumentCategory(String.valueOf(source.get("category"))),
            String.valueOf(source.get("fileName")), pdf, actorId,
            changeReason == null || changeReason.isBlank()
                ? "Initial document upload" : changeReason.trim(),
            snapshot, "CASE_DOCUMENT_UPLOAD",
            (OffsetDateTime) source.get("createdAt"), null, false,
            Boolean.TRUE.equals(source.get("sharedWithCustomer")));
    }

    @Transactional
    public Map<String, Object> createForDualPdf(UUID reportId, UUID actorId,
        byte[] pdf, String sourceFingerprint, List<String> sourceDocumentIds) {
        Map<String, Object> source = jdbc.query("""
            SELECT r.id,r.case_episode_id,r.report_type,r.version_number,r.generated_at,
                   r.generated_by,r.status,ce.customer_id
            FROM auralife.dual_pdf_reports r
            JOIN auralife.case_episodes ce ON ce.id=r.case_episode_id
            WHERE r.id=?
            """, (rs, row) -> dualPdfRow(rs), reportId)
            .stream().findFirst()
            .orElseThrow(() -> notFound("PDF_SOURCE_DOCUMENT_NOT_FOUND",
                "The source report was not found."));
        UUID caseId = (UUID) source.get("caseEpisodeId");
        String reportType = String.valueOf(source.get("reportType"));
        String documentKey = dualPdfKey(caseId, reportType);
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("sourceFingerprint", sourceFingerprint);
        snapshot.put("sourceDocumentIds", sourceDocumentIds);
        snapshot.put("reportType", reportType);
        snapshot.put("reportStatus", source.get("status"));
        snapshot.put("reportVersion", source.get("versionNumber"));
        String category = "CUSTOMER".equals(reportType)
            ? "CUSTOMER_REPORT" : "PRACTITIONER_APPROVED_REPORT";
        return createVersion(documentKey, caseId, "DUAL_PDF_REPORT", reportId,
            (UUID) source.get("customerId"), caseId, category,
            "auralife-" + reportType.toLowerCase(Locale.ROOT) + "-" + caseId + ".pdf",
            pdf, actorId, "Generated dual PDF report", snapshot,
            "DUAL_PDF_REPORT:" + reportType,
            (OffsetDateTime) source.get("generatedAt"), null, false, false);
    }

    @Transactional(readOnly = true)
    public UUID duplicateForCaseDocument(UUID versionGroupId, byte[] pdf) {
        if (pdf == null || pdf.length == 0) return null;
        return duplicateSourceDocumentId(caseDocumentKey(versionGroupId), sha256(pdf));
    }

    @Transactional
    public void setCaseDocumentVisibility(UUID sourceDocumentId, boolean visible) {
        UUID versionGroupId = jdbc.query("""
            SELECT version_group_id FROM auralife.case_documents WHERE id=? AND archived_at IS NULL
            """, (rs, row) -> rs.getObject("version_group_id", UUID.class), sourceDocumentId)
            .stream().findFirst()
            .orElseThrow(() -> notFound("PDF_SOURCE_DOCUMENT_NOT_FOUND",
                "The source document was not found."));
        setVisibilityIfPresent(caseDocumentKey(versionGroupId), visible);
    }

    @Transactional
    public void setDualPdfCustomerVisibility(UUID caseId, String reportType,
        boolean visible) {
        setVisibility(dualPdfKey(caseId, normalizeReportType(reportType)), visible);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> history(String role, UUID actorId,
        String sourceType, UUID sourceDocumentId) {
        ResolvedDocument document = resolveDocument(role, actorId, sourceType,
            sourceDocumentId);
        return jdbc.query("""
            SELECT v.id,v.document_key,v.document_id,v.source_type,v.source_document_id,
                   v.customer_id,v.case_episode_id,v.category,v.version_number,
                   v.file_name,v.storage_reference,v.file_size,v.pdf_sha256,
                   v.generated_at,v.generated_by,u.email AS generated_by_email,
                   v.change_reason,v.source_snapshot,v.generation_reference,
                   v.restored_from_version_id,v.created_at,
                   CASE WHEN c.current_version_id=v.id THEN 'CURRENT'
                        ELSE 'HISTORICAL' END AS status
            FROM auralife.pdf_document_versions v
            JOIN auralife.pdf_document_current c ON c.document_key=v.document_key
            LEFT JOIN auralife.users u ON u.id=v.generated_by
            WHERE v.document_key=? ORDER BY v.version_number DESC
            """, (rs, row) -> versionMetadataRow(rs), document.documentKey());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> details(String role, UUID actorId,
        String sourceType, UUID sourceDocumentId, UUID versionId) {
        ResolvedDocument document = resolveDocument(role, actorId, sourceType,
            sourceDocumentId);
        return versionMetadata(document.documentKey(), versionId);
    }

    @Transactional(readOnly = true)
    public byte[] pdf(String role, UUID actorId, String sourceType,
        UUID sourceDocumentId, UUID versionId, String action) {
        ResolvedDocument document = resolveDocument(role, actorId, sourceType,
            sourceDocumentId);
        Map<String, Object> version = versionRow(document.documentKey(), versionId);
        byte[] pdf = (byte[]) version.get("pdfData");
        verifyChecksum(pdf, String.valueOf(version.get("pdfSha256")));
        audit.record(actorId, "PREVIEW".equals(action)
                ? "PDF_VERSION_PREVIEWED" : "PDF_VERSION_DOWNLOADED",
            "PDF_DOCUMENT_VERSION", versionId, Map.of(),
            Map.of("documentKey", document.documentKey(), "version",
                version.get("versionNumber")), null, "SUCCESS", null, null, null);
        return pdf;
    }

    @Transactional
    public Map<String, Object> restore(String role, UUID actorId,
        String sourceType, UUID sourceDocumentId, UUID versionId, String reason) {
        if (!"ADMIN".equals(role)) {
            throw forbidden("PDF_RESTORE_ROLE_NOT_ALLOWED",
                "Only an administrator can restore a PDF version.");
        }
        if (reason == null || reason.isBlank()) {
            throw bad("PDF_RESTORE_REASON_REQUIRED",
                "A restoration reason is required.");
        }
        ResolvedDocument document = resolveDocument(role, actorId, sourceType,
            sourceDocumentId);
        Map<String, Object> source = versionRow(document.documentKey(), versionId);
        byte[] pdf = (byte[]) source.get("pdfData");
        verifyChecksum(pdf, String.valueOf(source.get("pdfSha256")));
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("restoredFromVersionId", versionId);
        snapshot.put("restoredFromVersion", source.get("versionNumber"));
        snapshot.put("restoredFromSha256", source.get("pdfSha256"));
        Map<String, Object> restored = createVersion(document.documentKey(),
            (UUID) source.get("documentId"), String.valueOf(source.get("sourceType")),
            (UUID) source.get("sourceDocumentId"), (UUID) source.get("customerId"),
            (UUID) source.get("caseEpisodeId"), String.valueOf(source.get("category")),
            String.valueOf(source.get("fileName")), pdf, actorId, reason.trim(),
            snapshot, "PDF_RESTORE", OffsetDateTime.now(), versionId, true,
            document.customerVisible());
        audit.record(actorId, "PDF_VERSION_RESTORED", "PDF_DOCUMENT_VERSION",
            (UUID) restored.get("id"), Map.of("sourceVersionId", versionId),
            Map.of("documentKey", document.documentKey(), "version",
                restored.get("versionNumber")), reason.trim(), "SUCCESS",
            null, null, null);
        return restored;
    }

    private Map<String, Object> createVersion(String documentKey, UUID documentId,
        String sourceType, UUID sourceDocumentId, UUID customerId,
        UUID caseEpisodeId, String category, String fileName, byte[] pdf,
        UUID actorId, String changeReason, Map<String, Object> sourceSnapshot,
        String generationReference, OffsetDateTime generatedAt,
        UUID restoredFromVersionId, boolean force, boolean customerVisible) {
        if (pdf == null || pdf.length == 0) {
            throw bad("PDF_DATA_REQUIRED", "PDF bytes are required.");
        }
        if (changeReason == null || changeReason.isBlank()) {
            throw bad("PDF_CHANGE_REASON_REQUIRED", "A change reason is required.");
        }
        String hash = sha256(pdf);
        if (!force) {
            UUID duplicate = duplicateSourceDocument(documentKey, hash);
            if (duplicate != null) {
                return versionMetadata(documentKey, duplicate);
            }
        }
        jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtext(?))",
            (rs, row) -> null, documentKey);
        if (!force) {
            UUID duplicate = duplicateSourceDocument(documentKey, hash);
            if (duplicate != null) {
                return versionMetadata(documentKey, duplicate);
            }
        }
        Integer versionNumber = jdbc.queryForObject("""
            SELECT COALESCE(MAX(version_number), 0) + 1
            FROM auralife.pdf_document_versions WHERE document_key=?
            """, Integer.class, documentKey);
        UUID versionId = UUID.randomUUID();
        String storageReference = "database:pdf_document_versions/" + versionId;
        jdbc.update("""
            INSERT INTO auralife.pdf_document_versions(
                id,document_key,document_id,source_type,source_document_id,customer_id,
                case_episode_id,category,version_number,file_name,storage_reference,
                file_size,pdf_data,pdf_sha256,generated_at,generated_by,
                change_reason,source_snapshot,generation_reference,
                restored_from_version_id)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?)
            """, versionId, documentKey, documentId, sourceType, sourceDocumentId,
            customerId, caseEpisodeId, category, versionNumber, fileName,
            storageReference, (long) pdf.length, pdf, hash, generatedAt, actorId,
            changeReason.trim(), json(sourceSnapshot), generationReference,
            restoredFromVersionId);
        jdbc.update("""
            INSERT INTO auralife.pdf_document_current(
                document_key,current_version_id,current_version_number,updated_at)
            VALUES (?, ?, ?, now())
            ON CONFLICT(document_key) DO UPDATE
            SET current_version_id=EXCLUDED.current_version_id,
                current_version_number=EXCLUDED.current_version_number,
                updated_at=now()
            """, documentKey, versionId, versionNumber);
        jdbc.update("""
            INSERT INTO auralife.pdf_document_access(
                document_key,source_type,document_id,customer_id,case_episode_id,
                category,customer_visible,updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, now())
            ON CONFLICT(document_key) DO UPDATE
            SET source_type=EXCLUDED.source_type,document_id=EXCLUDED.document_id,
                customer_id=EXCLUDED.customer_id,
                case_episode_id=EXCLUDED.case_episode_id,
                category=EXCLUDED.category,customer_visible=EXCLUDED.customer_visible,
                updated_at=now()
            """, documentKey, sourceType, documentId, customerId, caseEpisodeId,
            category, customerVisible);
        return versionMetadata(documentKey, versionId);
    }

    private UUID duplicateSourceDocument(String documentKey, String hash) {
        return jdbc.query("""
            SELECT v.id
            FROM auralife.pdf_document_versions v
            JOIN auralife.pdf_document_current c ON c.document_key=v.document_key
            WHERE c.document_key=? AND c.current_version_id=v.id
              AND v.pdf_sha256=?
            """, (rs, row) -> rs.getObject("id", UUID.class), documentKey, hash)
            .stream().findFirst().orElse(null);
    }

    private UUID duplicateSourceDocumentId(String documentKey, String hash) {
        return jdbc.query("""
            SELECT v.source_document_id
            FROM auralife.pdf_document_versions v
            JOIN auralife.pdf_document_current c ON c.document_key=v.document_key
            WHERE c.document_key=? AND c.current_version_id=v.id
              AND v.pdf_sha256=?
            """, (rs, row) -> rs.getObject("source_document_id", UUID.class),
            documentKey, hash)
            .stream().findFirst().orElse(null);
    }

    private void setVisibility(String documentKey, boolean visible) {
        if (jdbc.update("""
            UPDATE auralife.pdf_document_access
            SET customer_visible=?,updated_at=now() WHERE document_key=?
            """, visible, documentKey) == 0) {
            throw notFound("PDF_DOCUMENT_NOT_FOUND",
                "The PDF document history was not found.");
        }
    }

    private void setVisibilityIfPresent(String documentKey, boolean visible) {
        jdbc.update("""
            UPDATE auralife.pdf_document_access
            SET customer_visible=?,updated_at=now() WHERE document_key=?
            """, visible, documentKey);
    }

    private ResolvedDocument resolveDocument(String role, UUID actorId,
        String sourceType, UUID sourceDocumentId) {
        requireRole(actorId, role);
        String normalizedType = normalizeSourceType(sourceType);
        Map<String, Object> source;
        if ("CASE_DOCUMENT".equals(normalizedType)) {
            source = jdbc.query("""
                SELECT d.id,d.version_group_id,d.customer_id,d.case_episode_id,
                       d.shared_with_customer,d.archived_at
                FROM auralife.case_documents d WHERE d.id=?
                """, (rs, row) -> sourceDocumentRow(rs), sourceDocumentId)
                .stream().findFirst()
                .orElseThrow(() -> notFound("PDF_DOCUMENT_NOT_FOUND",
                    "The PDF document was not found."));
        } else {
            source = jdbc.query("""
                SELECT r.id,r.case_episode_id,r.report_type,ce.customer_id
                FROM auralife.dual_pdf_reports r
                JOIN auralife.case_episodes ce ON ce.id=r.case_episode_id
                WHERE r.id=?
                """, (rs, row) -> dualSourceRow(rs), sourceDocumentId)
                .stream().findFirst()
                .orElseThrow(() -> notFound("PDF_DOCUMENT_NOT_FOUND",
                    "The PDF document was not found."));
        }
        UUID documentId = "CASE_DOCUMENT".equals(normalizedType)
            ? (UUID) source.get("versionGroupId")
            : (UUID) source.get("caseEpisodeId");
        String documentKey = "CASE_DOCUMENT".equals(normalizedType)
            ? caseDocumentKey(documentId)
            : dualPdfKey(documentId, String.valueOf(source.get("reportType")));
        Map<String, Object> access = jdbc.query("""
            SELECT customer_visible FROM auralife.pdf_document_access
            WHERE document_key=? 
            """, (rs, row) -> {
                Map<String, Object> rowData = new LinkedHashMap<>();
                rowData.put("customerVisible", rs.getBoolean("customer_visible"));
                return rowData;
            }, documentKey)
            .stream().findFirst()
            .orElseThrow(() -> notFound("PDF_DOCUMENT_NOT_FOUND",
                "The PDF document history was not found."));
        UUID customerId = (UUID) source.get("customerId");
        UUID caseId = (UUID) source.get("caseEpisodeId");
        boolean visible = Boolean.TRUE.equals(access.get("customerVisible"));
        authorize(role, actorId, customerId, caseId, visible,
            "CASE_DOCUMENT".equals(normalizedType)
                ? source.get("archivedAt") : null);
        return new ResolvedDocument(documentKey, customerId, caseId, visible);
    }

    private void authorize(String role, UUID actorId, UUID customerId,
        UUID caseId, boolean customerVisible, Object archivedAt) {
        if ("ADMIN".equals(role)) return;
        if ("HEALER".equals(role)) {
            if (caseId == null) {
                throw forbidden("PDF_DOCUMENT_CASE_NOT_AUTHORIZED",
                    "This PDF document is not associated with an authorized case.");
            }
            Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.case_assignment_history cah
                JOIN auralife.healers h ON h.id=cah.healer_id
                WHERE cah.case_episode_id=? AND h.user_id=? AND cah.unassigned_at IS NULL
                """, Integer.class, caseId, actorId);
            if (count == null || count == 0) {
                throw forbidden("PDF_DOCUMENT_CASE_NOT_AUTHORIZED",
                    "This PDF document is not associated with your assigned case.");
            }
            return;
        }
        if ("CUSTOMER".equals(role)) {
            Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.customers
                WHERE id=? AND user_id=? 
                """, Integer.class, customerId, actorId);
            if (!customerVisible || archivedAt != null || count == null || count == 0) {
                throw forbidden("PDF_DOCUMENT_CUSTOMER_NOT_AUTHORIZED",
                    "This PDF document is not approved for your account.");
            }
            return;
        }
        throw forbidden("PDF_DOCUMENT_ROLE_NOT_ALLOWED",
            "This role cannot access PDF document history.");
    }

    private void requireRole(UUID actorId, String role) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.user_roles ur
            JOIN auralife.roles r ON r.id=ur.role_id
            WHERE ur.user_id=? AND r.code=?
            """, Integer.class, actorId, role);
        if (count == null || count == 0) {
            throw forbidden("PDF_DOCUMENT_ROLE_NOT_ALLOWED",
                "This login does not have the required PDF document role.");
        }
    }

    private Map<String, Object> versionMetadata(String documentKey, UUID versionId) {
        return jdbc.query("""
            SELECT v.id,v.document_key,v.document_id,v.source_type,v.source_document_id,
                   v.customer_id,v.case_episode_id,v.category,v.version_number,
                   v.file_name,v.storage_reference,v.file_size,v.pdf_sha256,
                   v.generated_at,v.generated_by,u.email AS generated_by_email,
                   v.change_reason,v.source_snapshot,v.generation_reference,
                   v.restored_from_version_id,v.created_at,
                   CASE WHEN c.current_version_id=v.id THEN 'CURRENT'
                        ELSE 'HISTORICAL' END AS status
            FROM auralife.pdf_document_versions v
            JOIN auralife.pdf_document_current c ON c.document_key=v.document_key
            LEFT JOIN auralife.users u ON u.id=v.generated_by
            WHERE v.document_key=? AND v.id=?
            """, (rs, row) -> versionMetadataRow(rs), documentKey, versionId)
            .stream().findFirst()
            .orElseThrow(() -> notFound("PDF_VERSION_NOT_FOUND",
                "The requested PDF version was not found."));
    }

    private Map<String, Object> versionRow(String documentKey, UUID versionId) {
        return jdbc.query("""
            SELECT v.id,v.document_key,v.document_id,v.source_type,v.source_document_id,
                   v.customer_id,v.case_episode_id,v.category,v.version_number,
                   v.file_name,v.storage_reference,v.file_size,v.pdf_data,v.pdf_sha256,
                   v.generated_at,v.generated_by,u.email AS generated_by_email,
                   v.change_reason,v.source_snapshot,v.generation_reference,
                   v.restored_from_version_id,v.created_at,
                   CASE WHEN c.current_version_id=v.id THEN 'CURRENT'
                        ELSE 'HISTORICAL' END AS status
            FROM auralife.pdf_document_versions v
            JOIN auralife.pdf_document_current c ON c.document_key=v.document_key
            LEFT JOIN auralife.users u ON u.id=v.generated_by
            WHERE v.document_key=? AND v.id=?
            """, (rs, row) -> versionRow(rs), documentKey, versionId)
            .stream().findFirst()
            .orElseThrow(() -> notFound("PDF_VERSION_NOT_FOUND",
                "The requested PDF version was not found."));
    }

    private Map<String, Object> versionMetadataRow(ResultSet rs)
        throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getObject("id", UUID.class));
        row.put("documentKey", rs.getString("document_key"));
        row.put("documentId", rs.getObject("document_id", UUID.class));
        row.put("sourceType", rs.getString("source_type"));
        row.put("sourceDocumentId", rs.getObject("source_document_id", UUID.class));
        row.put("customerId", rs.getObject("customer_id", UUID.class));
        row.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
        row.put("category", rs.getString("category"));
        row.put("versionNumber", rs.getInt("version_number"));
        row.put("fileName", rs.getString("file_name"));
        row.put("storageReference", rs.getString("storage_reference"));
        row.put("fileSize", rs.getLong("file_size"));
        row.put("pdfSha256", rs.getString("pdf_sha256"));
        row.put("generatedAt", rs.getObject("generated_at", OffsetDateTime.class));
        row.put("generatedBy", rs.getObject("generated_by", UUID.class));
        row.put("generatedByEmail", rs.getString("generated_by_email"));
        row.put("changeReason", rs.getString("change_reason"));
        row.put("sourceSnapshot", readJson(rs.getString("source_snapshot")));
        row.put("generationReference", rs.getString("generation_reference"));
        row.put("restoredFromVersionId",
            rs.getObject("restored_from_version_id", UUID.class));
        row.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
        row.put("status", rs.getString("status"));
        return row;
    }

    private Map<String, Object> versionRow(ResultSet rs) throws SQLException {
        Map<String, Object> row = versionMetadataRow(rs);
        row.put("pdfData", rs.getBytes("pdf_data"));
        return row;
    }

    private Map<String, Object> caseDocumentRow(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getObject("id", UUID.class));
        row.put("customerId", rs.getObject("customer_id", UUID.class));
        row.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
        row.put("versionGroupId", rs.getObject("version_group_id", UUID.class));
        row.put("versionNumber", rs.getInt("version_number"));
        row.put("fileName", rs.getString("file_name"));
        row.put("contentType", rs.getString("content_type"));
        row.put("documentDate", rs.getObject("document_date"));
        row.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
        row.put("sharedWithCustomer", rs.getBoolean("shared_with_customer"));
        row.put("category", rs.getString("category"));
        row.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
        return row;
    }

    private Map<String, Object> dualPdfRow(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getObject("id", UUID.class));
        row.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
        row.put("reportType", rs.getString("report_type"));
        row.put("versionNumber", rs.getInt("version_number"));
        row.put("generatedAt", rs.getObject("generated_at", OffsetDateTime.class));
        row.put("generatedBy", rs.getObject("generated_by", UUID.class));
        row.put("status", rs.getString("status"));
        row.put("customerId", rs.getObject("customer_id", UUID.class));
        return row;
    }

    private Map<String, Object> sourceDocumentRow(ResultSet rs)
        throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("versionGroupId", rs.getObject("version_group_id", UUID.class));
        row.put("customerId", rs.getObject("customer_id", UUID.class));
        row.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
        row.put("archivedAt", rs.getObject("archived_at", OffsetDateTime.class));
        return row;
    }

    private Map<String, Object> dualSourceRow(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
        row.put("reportType", rs.getString("report_type"));
        row.put("customerId", rs.getObject("customer_id", UUID.class));
        return row;
    }

    private String normalizeSourceType(String value) {
        String sourceType = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!List.of("CASE_DOCUMENT", "DUAL_PDF_REPORT").contains(sourceType)) {
            throw bad("PDF_SOURCE_TYPE_INVALID",
                "The PDF source type is not supported.");
        }
        return sourceType;
    }

    private String normalizeReportType(String value) {
        String reportType = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!List.of("CUSTOMER", "INTERNAL").contains(reportType)) {
            throw bad("DUAL_PDF_REPORT_TYPE_INVALID",
                "Use CUSTOMER or INTERNAL for the report type.");
        }
        return reportType;
    }

    private String caseDocumentKey(UUID documentId) {
        return "CASE_DOCUMENT:" + documentId;
    }

    private String dualPdfKey(UUID caseId, String reportType) {
        return "DUAL_PDF_REPORT:" + caseId + ":" + normalizeReportType(reportType);
    }

    private String caseDocumentCategory(String category) {
        return switch (category) {
            case "SESSION_REPORT" -> "SESSION_REPORT";
            case "INVOICE_RECEIPT" -> "BILLING_STATEMENT";
            case "FEEDBACK_RECORDING" -> "FEEDBACK_REPORT";
            case "CONSENT" -> "CUSTOMER_DOCUMENT";
            case "MEDICAL_WELLNESS" -> "HEALING_PROGRESS_REPORT";
            default -> "CUSTOMER_DOCUMENT";
        };
    }

    private void verifyChecksum(byte[] pdf, String expected) {
        if (!sha256(pdf).equals(expected)) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                "PDF_CHECKSUM_MISMATCH",
                "The stored PDF failed integrity verification.");
        }
    }

    static String sha256(byte[] value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value);
            StringBuilder result = new StringBuilder(64);
            for (byte item : digest) {
                result.append(String.format("%02x", item & 0xff));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.", ex);
        }
    }

    private String json(Map<String, Object> value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JacksonException ex) {
            throw new IllegalStateException("The PDF source snapshot could not be serialized.", ex);
        }
    }

    private Map<String, Object> readJson(String value) {
        if (value == null || value.isBlank()) return Map.of();
        try {
            return mapper.readValue(value,
                new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
        } catch (JacksonException ex) {
            throw new IllegalStateException("The PDF source snapshot is invalid.", ex);
        }
    }

    private ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    private ApiException forbidden(String code, String message) {
        return new ApiException(HttpStatus.FORBIDDEN, code, message);
    }

    private ApiException notFound(String code, String message) {
        return new ApiException(HttpStatus.NOT_FOUND, code, message);
    }

    private record ResolvedDocument(String documentKey, UUID customerId,
        UUID caseEpisodeId, boolean customerVisible) {
    }
}
