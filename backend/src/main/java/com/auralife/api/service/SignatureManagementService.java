package com.auralife.api.service;

import com.auralife.api.dto.ConsentTemplateRequest;
import com.auralife.api.dto.SignatureCaptureRequest;
import com.auralife.api.dto.SignaturePolicyRequest;
import com.auralife.api.dto.SignatureRequestCreateRequest;
import com.auralife.api.exception.ApiException;
import com.auralife.api.time.IndiaTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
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
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class SignatureManagementService {
    private static final int MAX_DRAWN_SIGNATURE_BYTES = 512 * 1024;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final AuditTrailService audit;
    private final SignatureCryptoService crypto;
    private final DualPdfReportService dualPdf;
    private final SignaturePdfRenderer renderer;

    public SignatureManagementService(JdbcTemplate jdbc, ObjectMapper mapper,
        AuditTrailService audit, SignatureCryptoService crypto,
        DualPdfReportService dualPdf, SignaturePdfRenderer renderer) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.audit = audit;
        this.crypto = crypto;
        this.dualPdf = dualPdf;
        this.renderer = renderer;
    }

    @Transactional
    public Map<String, Object> createConsentTemplate(UUID actorId,
        ConsentTemplateRequest request) {
        requireRole(actorId, "ADMIN");
        UUID id = jdbc.queryForObject("""
            INSERT INTO auralife.signature_consent_templates(
                code, locale, title, version, description, body, active, created_by)
            VALUES (?, ?, ?, ?, ?, ?, true, ?)
            RETURNING id
            """, UUID.class, request.code().trim(), request.locale().toUpperCase(Locale.ROOT),
            request.title().trim(), request.version().trim(), request.description().trim(),
            request.body().trim(), actorId);
        audit.record(actorId, "SIGNATURE_CONSENT_TEMPLATE_CREATED",
            "SIGNATURE_CONSENT_TEMPLATE", id, Map.of(),
            Map.of("code", request.code(), "locale", request.locale(),
                "version", request.version()), null, "SUCCESS", null, null, null);
        return template(id);
    }

    @Transactional
    public Map<String, Object> upsertPolicy(UUID actorId,
        SignaturePolicyRequest request) {
        requireRole(actorId, "ADMIN");
        if (request.allowedCaptureMethods() == null
            || request.allowedCaptureMethods().isEmpty()) {
            throw bad("SIGNATURE_CAPTURE_METHOD_REQUIRED",
                "Choose at least one signature capture method.");
        }
        jdbc.update("""
            INSERT INTO auralife.signature_policies(
                document_type, required_signer_role, allowed_capture_methods,
                require_consent, expiry_hours, enabled, updated_by, updated_at)
            VALUES (?, ?, ?::jsonb, ?, ?, ?, ?, now())
            ON CONFLICT (document_type) DO UPDATE SET
                required_signer_role=EXCLUDED.required_signer_role,
                allowed_capture_methods=EXCLUDED.allowed_capture_methods,
                require_consent=EXCLUDED.require_consent,
                expiry_hours=EXCLUDED.expiry_hours,
                enabled=EXCLUDED.enabled,
                updated_by=EXCLUDED.updated_by,
                updated_at=now()
            """, request.documentType(), request.requiredSignerRole(),
            json(request.allowedCaptureMethods()), request.requireConsent(),
            request.expiryHours(), request.enabled(), actorId);
        audit.record(actorId, "SIGNATURE_POLICY_UPDATED", "SIGNATURE_POLICY", null,
            Map.of(), Map.of("documentType", request.documentType(),
                "requiredSignerRole", request.requiredSignerRole(),
                "enabled", request.enabled()), null, "SUCCESS", null, null, null);
        return policy(request.documentType());
    }

    @Transactional
    public Map<String, Object> createRequest(UUID actorId,
        SignatureRequestCreateRequest request) {
        requireRole(actorId, "ADMIN");
        Map<String, Object> policy = policy(request.documentType());
        if (!Boolean.TRUE.equals(policy.get("enabled"))) {
            throw conflict("SIGNATURE_POLICY_DISABLED",
                "The signature policy is disabled.");
        }
        String requiredRole = value(policy.get("requiredSignerRole"), "");
        if (!hasRole(request.signerUserId(), requiredRole)) {
            throw bad("SIGNATURE_SIGNER_ROLE_MISMATCH",
                "The signer does not have the role required by this document policy.");
        }
        validateDocumentReferences(request);
        validateSignatureType(request);
        UUID templateId = null;
        String consentVersion = null;
        if (request.consentTemplateCode() != null
            && !request.consentTemplateCode().isBlank()) {
            Map<String, Object> template = template(
                request.consentTemplateCode().trim(),
                request.consentTemplateVersion());
            templateId = (UUID) template.get("id");
            consentVersion = value(template.get("version"), null);
        } else if (Boolean.TRUE.equals(policy.get("requireConsent"))) {
            throw bad("SIGNATURE_CONSENT_TEMPLATE_REQUIRED",
                "A consent template is required by this signature policy.");
        }

        String documentHash = sourceHash(request);
        OffsetDateTime expiresAt = request.expiresAt() == null
            ? OffsetDateTime.now(IndiaTime.ZONE)
                .plusHours(((Number) policy.get("expiryHours")).intValue())
            : request.expiresAt();
        if (expiresAt.isBefore(OffsetDateTime.now(IndiaTime.ZONE))) {
            throw bad("SIGNATURE_EXPIRY_INVALID",
                "The signature expiry must be in the future.");
        }
        UUID documentId = jdbc.queryForObject("""
            INSERT INTO auralife.signature_documents(
                document_type, document_title, document_version, customer_id,
                case_episode_id, therapy_session_id, source_document_type,
                source_document_id, source_document_version, document_payload,
                document_hash, status, created_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, 'AWAITING_SIGNATURE', ?)
            RETURNING id
            """, UUID.class, request.documentType(), request.documentTitle().trim(),
            request.documentVersion().trim(), request.customerId(),
            request.caseEpisodeId(), request.therapySessionId(),
            request.sourceDocumentType(), request.sourceDocumentId(),
            request.sourceDocumentVersion(), json(request.documentPayload()),
            documentHash, actorId);
        UUID requestId = jdbc.queryForObject("""
            INSERT INTO auralife.signature_requests(
                signature_document_id, signature_type, signer_user_id,
                signer_full_name, signer_role, consent_template_id,
                consent_version, status, requested_at, expires_at, created_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', now(), ?, ?)
            RETURNING id
            """, UUID.class, documentId, request.signatureType(),
            request.signerUserId(), request.signerFullName().trim(),
            requiredRole, templateId, consentVersion, expiresAt, actorId);
        audit.record(actorId, "SIGNATURE_REQUEST_CREATED", "SIGNATURE_REQUEST",
            requestId, Map.of(), Map.of("documentId", documentId,
                "documentType", request.documentType(),
                "signerUserId", request.signerUserId()), null, "SUCCESS",
            null, null, null);
        return Map.of("id", requestId, "documentId", documentId,
            "status", "PENDING");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> preview(UUID actorId, UUID requestId, String role) {
        requireRole(actorId, role);
        Map<String, Object> request = signatureRequest(requestId);
        requireRequestAccess(actorId, role, request);
        Map<String, Object> template = template(
            (UUID) request.get("consentTemplateId"));
        Map<String, Object> result = new LinkedHashMap<>(request);
        result.put("consent", template);
        result.put("customerName", customerName((UUID) request.get("customerId")));
        result.put("allowedCaptureMethods",
            policy(value(request.get("documentType"), "")).get("allowedCaptureMethods"));
        result.put("requireConsent",
            policy(value(request.get("documentType"), "")).get("requireConsent"));
        return result;
    }

    @Transactional
    public Map<String, Object> sign(UUID actorId, UUID requestId, String role,
        SignatureCaptureRequest capture, String ipAddress, String userAgent) {
        requireRole(actorId, role);
        Map<String, Object> request = signatureRequest(requestId);
        requireRequestAccess(actorId, role, request);
        if (!"PENDING".equals(request.get("status"))) {
            throw conflict("SIGNATURE_REQUEST_NOT_PENDING",
                "This signature request is no longer pending.");
        }
        if (((OffsetDateTime) request.get("expiresAt"))
            .isBefore(OffsetDateTime.now(IndiaTime.ZONE))) {
            expireRequest(requestId);
            throw conflict("SIGNATURE_REQUEST_EXPIRED",
                "This signature request has expired.");
        }
        Map<String, Object> policy = policy(value(request.get("documentType"), ""));
        List<?> allowed = (List<?>) policy.get("allowedCaptureMethods");
        if (!allowed.contains(capture.signatureMode())) {
            throw bad("SIGNATURE_CAPTURE_METHOD_NOT_ALLOWED",
                "This capture method is not allowed for this document.");
        }
        if (Boolean.TRUE.equals(policy.get("requireConsent"))
            && !capture.consentAccepted()) {
            throw bad("SIGNATURE_CONSENT_REQUIRED",
                "Explicit consent confirmation is required.");
        }
        if (!"JWT_SESSION".equals(capture.authenticationMethod())) {
            throw bad("SIGNATURE_AUTHENTICATION_METHOD_INVALID",
                "A current authenticated session is required.");
        }
        byte[] signatureBytes = signatureBytes(capture,
            value(request.get("signerFullName"), ""));
        byte[] encrypted = crypto.encrypt(signatureBytes);
        String signatureHash = sha256(signatureBytes);
        OffsetDateTime signedAt = OffsetDateTime.now(IndiaTime.ZONE);
        UUID practitionerId = null;
        if ("HEALER".equals(role) || "LEAD_PRACTITIONER".equals(role)) {
            practitionerId = jdbc.query("""
                SELECT id FROM auralife.healers WHERE user_id=?
                """, (rs, row) -> rs.getObject("id", UUID.class), actorId)
                .stream().findFirst().orElse(null);
        }
        String reference = "SIG-" + UUID.randomUUID().toString().replace("-", "")
            .substring(0, 24).toUpperCase(Locale.ROOT);
        jdbc.update("""
            INSERT INTO auralife.signature_records(
                signature_request_id, signer_user_id, customer_id, practitioner_id,
                signer_full_name, signer_role, authentication_method, capture_method,
                signature_data_encrypted, signature_data_hash, document_hash,
                document_version, consent_version, signed_at, timezone,
                ip_address, user_agent, verification_reference)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'Asia/Kolkata',
                ?::inet, ?, ?)
            """, requestId, actorId, request.get("customerId"), practitionerId,
            request.get("signerFullName"), request.get("signerRole"),
            capture.authenticationMethod(),
            capture.signatureMode(), encrypted, signatureHash,
            request.get("documentHash"), request.get("documentVersion"),
            request.get("consentVersion"), signedAt,
            ipAddress == null || ipAddress.isBlank() ? null : ipAddress,
            userAgent, reference);
        jdbc.update("""
            UPDATE auralife.signature_requests
            SET status='SIGNED', signed_at=?, updated_at=now()
            WHERE id=? AND status='PENDING'
            """, signedAt, requestId);
        jdbc.update("""
            UPDATE auralife.signature_documents
            SET status='SIGNED', updated_at=now()
            WHERE id=? AND status='AWAITING_SIGNATURE'
            """, request.get("documentId"));
        audit.record(actorId, "SIGNATURE_SUBMITTED", "SIGNATURE_REQUEST",
            requestId, Map.of("status", "PENDING"),
            Map.of("status", "SIGNED", "verificationReference", reference,
                "captureMethod", capture.signatureMode()), null, "SUCCESS",
            null, ipAddress, userAgent);
        return Map.of("requestId", requestId, "verificationReference", reference,
            "signedAt", signedAt, "status", "SIGNED");
    }

    @Transactional
    public Map<String, Object> reject(UUID actorId, UUID requestId, String role,
        String reason) {
        requireRole(actorId, role);
        Map<String, Object> request = signatureRequest(requestId);
        requireRequestAccess(actorId, role, request);
        if (!"PENDING".equals(request.get("status"))) {
            throw conflict("SIGNATURE_REQUEST_NOT_PENDING",
                "Only a pending signature request can be rejected.");
        }
        jdbc.update("""
            UPDATE auralife.signature_requests
            SET status='REJECTED', rejected_at=now(), rejection_reason=?, updated_at=now()
            WHERE id=? AND status='PENDING'
            """, reason == null || reason.isBlank() ? null : reason.trim(), requestId);
        jdbc.update("""
            UPDATE auralife.signature_documents
            SET status='REJECTED', updated_at=now()
            WHERE id=? AND status='AWAITING_SIGNATURE'
            """, request.get("documentId"));
        audit.record(actorId, "SIGNATURE_REQUEST_REJECTED", "SIGNATURE_REQUEST",
            requestId, Map.of("status", "PENDING"),
            Map.of("status", "REJECTED"), reason, "SUCCESS", null, null, null);
        return Map.of("requestId", requestId, "status", "REJECTED");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard(UUID actorId, String role,
        UUID customerId, UUID caseId, String documentType, String signer,
        LocalDate from, LocalDate to, String status) {
        requireRole(actorId, role);
        StringBuilder sql = new StringBuilder("""
            SELECT r.id,r.signature_document_id,r.signature_type,r.signer_user_id,
                   r.signer_full_name,r.signer_role,r.status,r.requested_at,
                   r.expires_at,r.signed_at,d.document_type,d.document_title,
                   d.document_version,d.customer_id,d.case_episode_id,
                   s.verification_reference,s.verification_status
            FROM auralife.signature_requests r
            JOIN auralife.signature_documents d ON d.id=r.signature_document_id
            LEFT JOIN auralife.signature_records s ON s.signature_request_id=r.id
            WHERE 1=1
            """);
        List<Object> args = new ArrayList<>();
        if (!"ADMIN".equals(role) && !"LEAD_PRACTITIONER".equals(role)) {
            sql.append(" AND r.signer_user_id=? ");
            args.add(actorId);
        }
        if ("LEAD_PRACTITIONER".equals(role)) {
            sql.append(" AND r.signer_role='LEAD_PRACTITIONER' ");
        }
        if (customerId != null) {
            sql.append(" AND d.customer_id=? ");
            args.add(customerId);
        }
        if (caseId != null) {
            sql.append(" AND d.case_episode_id=? ");
            args.add(caseId);
        }
        if (documentType != null && !documentType.isBlank()) {
            sql.append(" AND d.document_type=? ");
            args.add(documentType.trim().toUpperCase(Locale.ROOT));
        }
        if (signer != null && !signer.isBlank()) {
            sql.append(" AND (r.signer_full_name ILIKE ? OR cast(r.signer_user_id AS text) ILIKE ?) ");
            String term = "%" + signer.trim() + "%";
            args.add(term);
            args.add(term);
        }
        if (from != null) {
            sql.append(" AND r.requested_at >= ? ");
            args.add(from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime());
        }
        if (to != null) {
            sql.append(" AND r.requested_at < ? ");
            args.add(to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND r.status=? ");
            args.add(status.trim().toUpperCase(Locale.ROOT));
        }
        sql.append(" ORDER BY r.requested_at DESC LIMIT 250");
        List<Map<String, Object>> items = jdbc.query(sql.toString(),
            (rs, row) -> dashboardRow(rs), args.toArray());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("pending", items.stream()
            .filter(item -> "PENDING".equals(item.get("status"))).count());
        result.put("completed", items.stream()
            .filter(item -> "SIGNED".equals(item.get("status"))).count());
        result.put("rejected", items.stream()
            .filter(item -> "REJECTED".equals(item.get("status"))).count());
        result.put("expired", items.stream()
            .filter(item -> "EXPIRED".equals(item.get("status"))).count());
        return result;
    }

    @Transactional(readOnly = true)
    public byte[] finalizedPdf(UUID actorId, UUID requestId, String role) {
        requireRole(actorId, role);
        Map<String, Object> request = signatureRequest(requestId);
        requireRequestAccess(actorId, role, request);
        if (!"SIGNED".equals(request.get("status"))) {
            throw conflict("SIGNATURE_NOT_FINALIZED",
                "Only a finalized signature can be exported.");
        }
        Map<String, Object> record = signatureRecord(requestId);
        Map<String, Object> metadata = signatureMetadata(request, record);
        if ("DUAL_PDF_REPORT".equals(request.get("sourceDocumentType"))) {
            if (!"CUSTOMER_REPORT_ACKNOWLEDGEMENT".equals(request.get("documentType"))) {
                throw bad("SIGNATURE_PDF_SOURCE_NOT_SUPPORTED",
                    "This source document cannot be rendered as a signed report.");
            }
            return dualPdf.signedCustomerPdf(actorId,
                (UUID) request.get("caseEpisodeId"),
                (UUID) request.get("sourceDocumentId"), metadata);
        }
        return renderer.render(request, metadata);
    }

    @Transactional
    public Map<String, Object> verify(String reference, String ipAddress,
        String userAgent) {
        Map<String, Object> record = jdbc.query("""
            SELECT sr.id,sr.signature_request_id,sr.signer_full_name,sr.signer_role,
                   sr.document_hash,sr.document_version,sr.signed_at,
                   sr.verification_reference,sr.verification_status,
                   r.signature_document_id,d.document_type,d.document_title,
                   d.source_document_type,d.source_document_id,
                   d.source_document_version
            FROM auralife.signature_records sr
            JOIN auralife.signature_requests r ON r.id=sr.signature_request_id
            JOIN auralife.signature_documents d ON d.id=r.signature_document_id
            WHERE sr.verification_reference=?
            """, (rs, row) -> verificationRow(rs), reference)
            .stream().findFirst().orElse(null);
        if (record == null) {
            return Map.of("verificationReference", reference,
                "status", "NOT_FOUND", "message",
                "No signature record was found for this reference.");
        }
        String currentHash = currentHash(record);
        boolean valid = value(record.get("documentHash"), "").equals(currentHash);
        String status = valid ? "VERIFIED" : "INTEGRITY_FAILED";
        jdbc.update("""
            INSERT INTO auralife.signature_verifications(
                signature_record_id, verification_reference, result,
                ip_address, user_agent)
            VALUES (?, ?, ?, ?::inet, ?)
            """, record.get("id"), reference, status,
            ipAddress == null || ipAddress.isBlank() ? null : ipAddress, userAgent);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("verificationReference", reference);
        result.put("status", status);
        result.put("documentTitle", record.get("documentTitle"));
        result.put("documentType", record.get("documentType"));
        result.put("documentVersion", record.get("documentVersion"));
        result.put("signerName", record.get("signerFullName"));
        result.put("signerDesignation", record.get("signerRole"));
        result.put("signedAt", record.get("signedAt"));
        result.put("timezone", "Asia/Kolkata");
        result.put("documentHash", record.get("documentHash"));
        result.put("integrityVerified", valid);
        return result;
    }

    @Scheduled(cron = "0 * * * * *")
    @Transactional
    public void expireRequests() {
        List<UUID> ids = jdbc.query("""
            SELECT id FROM auralife.signature_requests
            WHERE status='PENDING' AND expires_at < now()
            """, (rs, row) -> rs.getObject("id", UUID.class));
        for (UUID id : ids) expireRequest(id);
    }

    private void expireRequest(UUID requestId) {
        jdbc.update("""
            UPDATE auralife.signature_requests
            SET status='EXPIRED', updated_at=now()
            WHERE id=? AND status='PENDING'
            """, requestId);
        jdbc.update("""
            UPDATE auralife.signature_documents d
            SET status='EXPIRED', updated_at=now()
            FROM auralife.signature_requests r
            WHERE r.id=? AND r.signature_document_id=d.id
              AND d.status='AWAITING_SIGNATURE'
            """, requestId);
    }

    private Map<String, Object> signatureRequest(UUID requestId) {
        return jdbc.query("""
            SELECT r.id,r.signature_document_id,r.signature_type,r.signer_user_id,
                   r.signer_full_name,r.signer_role,r.consent_template_id,
                   r.consent_version,r.status,r.requested_at,r.expires_at,
                   r.signed_at,r.rejected_at,r.rejection_reason,r.created_by,
                   d.document_type,d.document_title,d.document_version,
                   d.customer_id,d.case_episode_id,d.therapy_session_id,
                   d.source_document_type,d.source_document_id,
                   d.source_document_version,d.document_payload::text,d.document_hash,
                   d.status AS document_status
            FROM auralife.signature_requests r
            JOIN auralife.signature_documents d ON d.id=r.signature_document_id
            WHERE r.id=?
            """, (rs, row) -> requestRow(rs), requestId)
            .stream().findFirst().orElseThrow(() ->
                bad("SIGNATURE_REQUEST_NOT_FOUND",
                    "The signature request was not found."));
    }

    private Map<String, Object> signatureRecord(UUID requestId) {
        return jdbc.query("""
            SELECT id,signature_request_id,signer_user_id,signer_full_name,
                   signer_role,authentication_method,capture_method,
                   signature_data_encrypted,signature_data_hash,document_hash,
                   document_version,consent_version,signed_at,timezone,
                   verification_reference,verification_status
            FROM auralife.signature_records WHERE signature_request_id=?
            """,             (rs, ignored) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("signerFullName", rs.getString("signer_full_name"));
                item.put("signerRole", rs.getString("signer_role"));
                item.put("captureMethod", rs.getString("capture_method"));
                item.put("signatureDataEncrypted",
                    rs.getBytes("signature_data_encrypted"));
                item.put("signedAt", rs.getObject("signed_at", OffsetDateTime.class));
                item.put("verificationReference",
                    rs.getString("verification_reference"));
                item.put("verificationStatus", rs.getString("verification_status"));
                return item;
            }, requestId).stream().findFirst().orElseThrow(() ->
                bad("SIGNATURE_RECORD_NOT_FOUND",
                    "The finalized signature record was not found."));
    }

    private void requireRequestAccess(UUID actorId, String role,
        Map<String, Object> request) {
        if (!actorId.equals(request.get("signerUserId"))) {
            throw forbidden("SIGNATURE_SIGNER_MISMATCH",
                "A signer cannot act on another person's signature request.");
        }
        if ("CUSTOMER".equals(role)) {
            Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.customers
                WHERE id=? AND user_id=?
                """, Integer.class, request.get("customerId"), actorId);
            if (count == null || count == 0) {
                throw forbidden("SIGNATURE_CUSTOMER_MISMATCH",
                    "This signature request does not belong to the current customer.");
            }
        } else if ("HEALER".equals(role)) {
            Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.healers
                WHERE user_id=? AND active=true
                """, Integer.class, actorId);
            if (count == null || count == 0) {
                throw forbidden("SIGNATURE_HEALER_NOT_AUTHORIZED",
                    "The current healer is not authorized to sign.");
            }
        }
    }

    private void validateDocumentReferences(SignatureRequestCreateRequest request) {
        if ("CUSTOMER_CONSENT".equals(request.documentType())
            || "CUSTOMER_REPORT_ACKNOWLEDGEMENT".equals(request.documentType())) {
            if (request.customerId() == null) {
                throw bad("SIGNATURE_CUSTOMER_REQUIRED",
                    "A customer ID is required for this document.");
            }
        }
        if ("DUAL_PDF_REPORT".equals(request.sourceDocumentType())) {
            if (request.sourceDocumentId() == null
                || request.sourceDocumentVersion() == null) {
                throw bad("SIGNATURE_SOURCE_VERSION_REQUIRED",
                    "The source document and version are required.");
            }
        }
        if ("CUSTOMER_REPORT_ACKNOWLEDGEMENT".equals(request.documentType())
            && !"DUAL_PDF_REPORT".equals(request.sourceDocumentType())) {
            throw bad("SIGNATURE_REPORT_SOURCE_REQUIRED",
                "Customer report acknowledgement requires a dual PDF report source.");
        }
        if (request.sourceDocumentType() != null
            && !"DUAL_PDF_REPORT".equals(request.sourceDocumentType())) {
            throw bad("SIGNATURE_SOURCE_TYPE_INVALID",
                "Only DUAL_PDF_REPORT source documents are supported.");
        }
    }

    private void validateSignatureType(SignatureRequestCreateRequest request) {
        String expected = switch (request.documentType()) {
            case "CUSTOMER_CONSENT", "CUSTOMER_REPORT_ACKNOWLEDGEMENT" ->
                "CUSTOMER_ELECTRONIC_SIGNATURE";
            case "HEALER_SIGNATURE" -> "HEALER_SIGNATURE";
            case "LEAD_PRACTITIONER_APPROVAL" ->
                "LEAD_PRACTITIONER_APPROVAL_SIGNATURE";
            case "ADMIN_AUTHORIZATION" -> "ADMIN_AUTHORIZATION_SIGNATURE";
            default -> "";
        };
        if (!expected.equals(request.signatureType())) {
            throw bad("SIGNATURE_TYPE_MISMATCH",
                "The signature type does not match the document type.");
        }
    }

    private String sourceHash(SignatureRequestCreateRequest request) {
        if ("DUAL_PDF_REPORT".equals(request.sourceDocumentType())) {
            String hash = jdbc.query("""
                SELECT pdf_sha256 FROM auralife.dual_pdf_reports
                WHERE id=? AND version_number=? AND report_type='CUSTOMER'
                """, (rs, row) -> rs.getString("pdf_sha256"),
                request.sourceDocumentId(), request.sourceDocumentVersion())
                .stream().findFirst().orElseThrow(() ->
                    bad("SIGNATURE_SOURCE_DOCUMENT_NOT_FOUND",
                        "The source report version was not found."));
            return hash;
        }
        Map<String, Object> hashSource = new LinkedHashMap<>();
        hashSource.put("documentTitle", request.documentTitle());
        hashSource.put("documentVersion", request.documentVersion());
        hashSource.put("payload", request.documentPayload());
        return sha256(mapperBytes(hashSource));
    }

    private byte[] signatureBytes(SignatureCaptureRequest capture,
        String signerName) {
        if ("TYPED".equals(capture.signatureMode())) {
            String typed = capture.signatureData().trim();
            if (!typed.equalsIgnoreCase(signerName.trim())) {
                throw bad("SIGNATURE_TYPED_NAME_MISMATCH",
                    "Type the full signer name exactly as recorded.");
            }
            return typed.getBytes(StandardCharsets.UTF_8);
        }
        String value = capture.signatureData().trim();
        if (!value.startsWith("data:image/png;base64,")) {
            throw bad("SIGNATURE_DRAWN_DATA_INVALID",
                "Drawn signatures must be PNG data.");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(value.substring(value.indexOf(',') + 1));
        } catch (IllegalArgumentException ex) {
            throw bad("SIGNATURE_DRAWN_DATA_INVALID",
                "The drawn signature data is invalid.");
        }
        if (bytes.length == 0 || bytes.length > MAX_DRAWN_SIGNATURE_BYTES
            || bytes.length < 8
            || bytes[0] != (byte) 0x89 || bytes[1] != 0x50
            || bytes[2] != 0x4e || bytes[3] != 0x47) {
            throw bad("SIGNATURE_DRAWN_DATA_INVALID",
                "The drawn signature must be a valid PNG under 512 KB.");
        }
        return bytes;
    }

    private String currentHash(Map<String, Object> record) {
        if ("DUAL_PDF_REPORT".equals(record.get("sourceDocumentType"))) {
            return jdbc.query("""
                SELECT pdf_sha256 FROM auralife.dual_pdf_reports
                WHERE id=? AND version_number=? AND report_type='CUSTOMER'
                """, (rs, row) -> rs.getString("pdf_sha256"),
                record.get("sourceDocumentId"),
                record.get("sourceDocumentVersion"))
                .stream().findFirst().orElse("");
        }
        return jdbc.query("""
            SELECT document_hash FROM auralife.signature_documents
            WHERE id=? AND status='SIGNED'
            """, (rs, row) -> rs.getString("document_hash"),
            record.get("signatureDocumentId"))
            .stream().findFirst().orElse("");
    }

    private Map<String, Object> signatureMetadata(Map<String, Object> request,
        Map<String, Object> record) {
        byte[] signatureData = crypto.decrypt(
            (byte[]) record.get("signatureDataEncrypted"));
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("signerName", record.get("signerFullName"));
        metadata.put("signerDesignation", record.get("signerRole"));
        metadata.put("signedAt", record.get("signedAt"));
        metadata.put("documentVersion", request.get("documentVersion"));
        metadata.put("verificationReference",
            record.get("verificationReference"));
        metadata.put("status", record.get("verificationStatus"));
        metadata.put("captureMethod", record.get("captureMethod"));
        if ("DRAWN".equals(record.get("captureMethod"))) {
            metadata.put("signatureImageBase64",
                Base64.getEncoder().encodeToString(signatureData));
        } else {
            metadata.put("typedSignature", new String(signatureData,
                StandardCharsets.UTF_8));
        }
        return metadata;
    }

    private void requireRole(UUID actorId, String role) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.user_roles ur
            JOIN auralife.roles r ON r.id=ur.role_id
            WHERE ur.user_id=? AND r.code=?
            """, Integer.class, actorId, role);
        if (count == null || count == 0) {
            throw forbidden("SIGNATURE_ROLE_NOT_AUTHORIZED",
                "The current authenticated role cannot perform this action.");
        }
    }

    private boolean hasRole(UUID signerUserId, String requiredRole) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.user_roles ur
            JOIN auralife.roles r ON r.id=ur.role_id
            WHERE ur.user_id=? AND r.code=?
            """, Integer.class, signerUserId, requiredRole);
        return count != null && count > 0;
    }

    private Map<String, Object> policy(String documentType) {
        return jdbc.query("""
            SELECT document_type,required_signer_role,allowed_capture_methods::text,
                   require_consent,expiry_hours,enabled
            FROM auralife.signature_policies WHERE document_type=?
            """, (rs, row) -> {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("documentType", rs.getString("document_type"));
                map.put("requiredSignerRole", rs.getString("required_signer_role"));
                map.put("allowedCaptureMethods", parseList(
                    rs.getString("allowed_capture_methods")));
                map.put("requireConsent", rs.getBoolean("require_consent"));
                map.put("expiryHours", rs.getInt("expiry_hours"));
                map.put("enabled", rs.getBoolean("enabled"));
                return map;
            }, documentType).stream().findFirst().orElseThrow(() ->
                bad("SIGNATURE_POLICY_NOT_FOUND",
                    "No signature policy exists for this document type."));
    }

    private Map<String, Object> template(UUID templateId) {
        if (templateId == null) return Map.of();
        return jdbc.query("""
            SELECT id,code,locale,title,version,description,body,active,created_at
            FROM auralife.signature_consent_templates WHERE id=?
            """, (rs, row) -> templateRow(rs), templateId)
            .stream().findFirst().orElseThrow(() ->
                bad("SIGNATURE_CONSENT_TEMPLATE_NOT_FOUND",
                    "The consent template was not found."));
    }

    private Map<String, Object> template(String code, String version) {
        StringBuilder sql = new StringBuilder("""
            SELECT id,code,locale,title,version,description,body,active,created_at
            FROM auralife.signature_consent_templates
            WHERE code=? AND active=true
            """);
        List<Object> args = new ArrayList<>();
        args.add(code);
        if (version != null && !version.isBlank()) {
            sql.append(" AND version=? ");
            args.add(version);
        }
        sql.append(" ORDER BY created_at DESC LIMIT 1");
        return jdbc.query(sql.toString(), (rs, row) -> templateRow(rs),
            args.toArray()).stream().findFirst().orElseThrow(() ->
                bad("SIGNATURE_CONSENT_TEMPLATE_NOT_FOUND",
                    "The requested consent template was not found."));
    }

    private String customerName(UUID customerId) {
        if (customerId == null) return null;
        return jdbc.query("""
            SELECT full_name FROM auralife.customers WHERE id=?
            """, (rs, row) -> rs.getString("full_name"), customerId)
            .stream().findFirst().orElse(null);
    }

    private List<String> parseList(String json) {
        try {
            return mapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (JacksonException ex) {
            throw new IllegalStateException("The signature policy is invalid.", ex);
        }
    }

    private byte[] mapperBytes(Object value) {
        try {
            return mapper.writeValueAsBytes(value);
        } catch (JacksonException ex) {
            throw new IllegalStateException("The signature document could not be serialized.", ex);
        }
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JacksonException ex) {
            throw new IllegalStateException("The signature value could not be serialized.", ex);
        }
    }

    private String sha256(byte[] value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value);
            StringBuilder output = new StringBuilder();
            for (byte item : hash) output.append(String.format("%02x", item));
            return output.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("The signature checksum could not be generated.", ex);
        }
    }

    private Map<String, Object> requestRow(java.sql.ResultSet rs)
        throws java.sql.SQLException {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", rs.getObject("id", UUID.class));
        map.put("signatureDocumentId",
            rs.getObject("signature_document_id", UUID.class));
        map.put("documentId", rs.getObject("signature_document_id", UUID.class));
        map.put("signatureType", rs.getString("signature_type"));
        map.put("signerUserId", rs.getObject("signer_user_id", UUID.class));
        map.put("signerFullName", rs.getString("signer_full_name"));
        map.put("signerRole", rs.getString("signer_role"));
        map.put("consentTemplateId", rs.getObject("consent_template_id", UUID.class));
        map.put("consentVersion", rs.getString("consent_version"));
        map.put("status", rs.getString("status"));
        map.put("requestedAt", rs.getObject("requested_at", OffsetDateTime.class));
        map.put("expiresAt", rs.getObject("expires_at", OffsetDateTime.class));
        map.put("signedAt", rs.getObject("signed_at", OffsetDateTime.class));
        map.put("documentType", rs.getString("document_type"));
        map.put("documentTitle", rs.getString("document_title"));
        map.put("documentVersion", rs.getString("document_version"));
        map.put("customerId", rs.getObject("customer_id", UUID.class));
        map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
        map.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
        map.put("sourceDocumentType", rs.getString("source_document_type"));
        map.put("sourceDocumentId", rs.getObject("source_document_id", UUID.class));
        map.put("sourceDocumentVersion",
            rs.getObject("source_document_version", Integer.class));
        map.put("documentPayload", parseMap(rs.getString("document_payload")));
        map.put("documentHash", rs.getString("document_hash"));
        map.put("documentStatus", rs.getString("document_status"));
        return map;
    }

    private Map<String, Object> dashboardRow(java.sql.ResultSet rs)
        throws java.sql.SQLException {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", rs.getObject("id", UUID.class));
        map.put("documentId", rs.getObject("signature_document_id", UUID.class));
        map.put("signatureType", rs.getString("signature_type"));
        map.put("signerUserId", rs.getObject("signer_user_id", UUID.class));
        map.put("signerFullName", rs.getString("signer_full_name"));
        map.put("signerRole", rs.getString("signer_role"));
        map.put("status", rs.getString("status"));
        map.put("requestedAt", rs.getObject("requested_at", OffsetDateTime.class));
        map.put("expiresAt", rs.getObject("expires_at", OffsetDateTime.class));
        map.put("signedAt", rs.getObject("signed_at", OffsetDateTime.class));
        map.put("documentType", rs.getString("document_type"));
        map.put("documentTitle", rs.getString("document_title"));
        map.put("documentVersion", rs.getString("document_version"));
        map.put("customerId", rs.getObject("customer_id", UUID.class));
        map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
        map.put("verificationReference",
            rs.getString("verification_reference"));
        map.put("verificationStatus", rs.getString("verification_status"));
        return map;
    }

    private Map<String, Object> templateRow(java.sql.ResultSet rs)
        throws java.sql.SQLException {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", rs.getObject("id", UUID.class));
        map.put("code", rs.getString("code"));
        map.put("locale", rs.getString("locale"));
        map.put("title", rs.getString("title"));
        map.put("version", rs.getString("version"));
        map.put("description", rs.getString("description"));
        map.put("body", rs.getString("body"));
        map.put("active", rs.getBoolean("active"));
        map.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
        return map;
    }

    private Map<String, Object> verificationRow(java.sql.ResultSet rs)
        throws java.sql.SQLException {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", rs.getObject("id", UUID.class));
        map.put("signatureDocumentId",
            rs.getObject("signature_document_id", UUID.class));
        map.put("signerFullName", rs.getString("signer_full_name"));
        map.put("signerRole", rs.getString("signer_role"));
        map.put("documentHash", rs.getString("document_hash"));
        map.put("documentVersion", rs.getString("document_version"));
        map.put("signedAt", rs.getObject("signed_at", OffsetDateTime.class));
        map.put("verificationStatus", rs.getString("verification_status"));
        map.put("documentTitle", rs.getString("document_title"));
        map.put("documentType", rs.getString("document_type"));
        map.put("sourceDocumentType", rs.getString("source_document_type"));
        map.put("sourceDocumentId", rs.getObject("source_document_id", UUID.class));
        map.put("sourceDocumentVersion",
            rs.getObject("source_document_version", Integer.class));
        return map;
    }

    private Map<String, Object> parseMap(String json) {
        try {
            return mapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (JacksonException ex) {
            throw new IllegalStateException("The signature document payload is invalid.", ex);
        }
    }

    private String value(Object value, String fallback) {
        return value == null || value.toString().isBlank()
            ? fallback : value.toString();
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
