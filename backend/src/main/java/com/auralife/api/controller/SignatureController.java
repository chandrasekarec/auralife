package com.auralife.api.controller;

import com.auralife.api.dto.ConsentTemplateRequest;
import com.auralife.api.dto.SignatureCaptureRequest;
import com.auralife.api.dto.SignaturePolicyRequest;
import com.auralife.api.dto.SignatureRequestCreateRequest;
import com.auralife.api.service.SignatureManagementService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class SignatureController {
    private final SignatureManagementService service;

    public SignatureController(SignatureManagementService service) {
        this.service = service;
    }

    @GetMapping("/signatures/verify/{reference}")
    public Map<String, Object> verify(@PathVariable String reference,
        HttpServletRequest request) {
        return service.verify(reference, request.getRemoteAddr(),
            request.getHeader("User-Agent"));
    }

    @PostMapping("/admin/signatures/templates")
    public Map<String, Object> createTemplate(
        @Valid @RequestBody ConsentTemplateRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.createConsentTemplate(actor(jwt), request);
    }

    @PostMapping("/admin/signatures/policies")
    public Map<String, Object> upsertPolicy(
        @Valid @RequestBody SignaturePolicyRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.upsertPolicy(actor(jwt), request);
    }

    @PostMapping("/admin/signatures/requests")
    public Map<String, Object> createRequest(
        @Valid @RequestBody SignatureRequestCreateRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.createRequest(actor(jwt), request);
    }

    @GetMapping("/customer/signatures/dashboard")
    public Map<String, Object> customerDashboard(
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID caseId,
        @RequestParam(required = false) String documentType,
        @RequestParam(required = false) String signer,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String status,
        @AuthenticationPrincipal Jwt jwt) {
        return dashboard("CUSTOMER", jwt, customerId, caseId, documentType,
            signer, from, to, status);
    }

    @GetMapping("/healer/signatures/dashboard")
    public Map<String, Object> healerDashboard(
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID caseId,
        @RequestParam(required = false) String documentType,
        @RequestParam(required = false) String signer,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String status,
        @AuthenticationPrincipal Jwt jwt) {
        return dashboard("HEALER", jwt, customerId, caseId, documentType,
            signer, from, to, status);
    }

    @GetMapping("/lead/signatures/dashboard")
    public Map<String, Object> leadDashboard(
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID caseId,
        @RequestParam(required = false) String documentType,
        @RequestParam(required = false) String signer,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String status,
        @AuthenticationPrincipal Jwt jwt) {
        return dashboard("LEAD_PRACTITIONER", jwt, customerId, caseId,
            documentType, signer, from, to, status);
    }

    @GetMapping("/admin/signatures/dashboard")
    public Map<String, Object> adminDashboard(
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID caseId,
        @RequestParam(required = false) String documentType,
        @RequestParam(required = false) String signer,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String status,
        @AuthenticationPrincipal Jwt jwt) {
        return dashboard("ADMIN", jwt, customerId, caseId, documentType,
            signer, from, to, status);
    }

    @GetMapping("/customer/signatures/{requestId}/preview")
    public Map<String, Object> customerPreview(@PathVariable UUID requestId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.preview(actor(jwt), requestId, "CUSTOMER");
    }

    @GetMapping("/healer/signatures/{requestId}/preview")
    public Map<String, Object> healerPreview(@PathVariable UUID requestId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.preview(actor(jwt), requestId, "HEALER");
    }

    @GetMapping("/lead/signatures/{requestId}/preview")
    public Map<String, Object> leadPreview(@PathVariable UUID requestId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.preview(actor(jwt), requestId, "LEAD_PRACTITIONER");
    }

    @PostMapping("/customer/signatures/{requestId}/sign")
    public Map<String, Object> customerSign(@PathVariable UUID requestId,
        @Valid @RequestBody SignatureCaptureRequest request,
        @AuthenticationPrincipal Jwt jwt, HttpServletRequest http) {
        return sign("CUSTOMER", requestId, request, jwt, http);
    }

    @PostMapping("/healer/signatures/{requestId}/sign")
    public Map<String, Object> healerSign(@PathVariable UUID requestId,
        @Valid @RequestBody SignatureCaptureRequest request,
        @AuthenticationPrincipal Jwt jwt, HttpServletRequest http) {
        return sign("HEALER", requestId, request, jwt, http);
    }

    @PostMapping("/lead/signatures/{requestId}/sign")
    public Map<String, Object> leadSign(@PathVariable UUID requestId,
        @Valid @RequestBody SignatureCaptureRequest request,
        @AuthenticationPrincipal Jwt jwt, HttpServletRequest http) {
        return sign("LEAD_PRACTITIONER", requestId, request, jwt, http);
    }

    @PostMapping("/admin/signatures/{requestId}/sign")
    public Map<String, Object> adminSign(@PathVariable UUID requestId,
        @Valid @RequestBody SignatureCaptureRequest request,
        @AuthenticationPrincipal Jwt jwt, HttpServletRequest http) {
        return sign("ADMIN", requestId, request, jwt, http);
    }

    @PostMapping({"/customer/signatures/{requestId}/reject",
        "/healer/signatures/{requestId}/reject",
        "/lead/signatures/{requestId}/reject",
        "/admin/signatures/{requestId}/reject"})
    public Map<String, Object> reject(@PathVariable UUID requestId,
        @RequestBody(required = false) Map<String, String> body,
        @AuthenticationPrincipal Jwt jwt,
        HttpServletRequest http) {
        String role = role(http);
        return service.reject(actor(jwt), requestId, role,
            body == null ? null : body.get("reason"));
    }

    @GetMapping(value = {
        "/customer/signatures/{requestId}/download",
        "/healer/signatures/{requestId}/download",
        "/lead/signatures/{requestId}/download",
        "/admin/signatures/{requestId}/download"
    }, produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> download(@PathVariable UUID requestId,
        @AuthenticationPrincipal Jwt jwt, HttpServletRequest http) {
        byte[] pdf = service.finalizedPdf(actor(jwt), requestId, role(http));
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"auralife-signature-" + requestId + ".pdf\"")
            .header("X-Content-Type-Options", "nosniff")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf);
    }

    private Map<String, Object> dashboard(String role, Jwt jwt,
        UUID customerId, UUID caseId, String documentType, String signer,
        LocalDate from, LocalDate to, String status) {
        return service.dashboard(actor(jwt), role, customerId, caseId,
            documentType, signer, from, to, status);
    }

    private Map<String, Object> sign(String role, UUID requestId,
        SignatureCaptureRequest request, Jwt jwt, HttpServletRequest http) {
        return service.sign(actor(jwt), requestId, role, request,
            http.getRemoteAddr(), http.getHeader("User-Agent"));
    }

    private String role(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.contains("/customer/")) return "CUSTOMER";
        if (path.contains("/healer/")) return "HEALER";
        if (path.contains("/lead/")) return "LEAD_PRACTITIONER";
        if (path.contains("/admin/")) return "ADMIN";
        throw new IllegalArgumentException("Unsupported signature role.");
    }

    private UUID actor(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
