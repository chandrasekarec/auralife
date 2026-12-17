package com.auralife.api.controller;

import com.auralife.api.dto.PdfRestoreRequest;
import com.auralife.api.service.PdfVersionHistoryService;
import jakarta.validation.Valid;
import java.util.List;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class PdfVersionHistoryController {
    private final PdfVersionHistoryService service;

    public PdfVersionHistoryController(PdfVersionHistoryService service) {
        this.service = service;
    }

    @GetMapping("/admin/pdf-versions/{sourceType}/{sourceDocumentId}")
    public List<Map<String, Object>> adminHistory(@PathVariable String sourceType,
        @PathVariable UUID sourceDocumentId, @AuthenticationPrincipal Jwt jwt) {
        return service.history("ADMIN", actor(jwt), sourceType, sourceDocumentId);
    }

    @GetMapping("/healer/pdf-versions/{sourceType}/{sourceDocumentId}")
    public List<Map<String, Object>> healerHistory(@PathVariable String sourceType,
        @PathVariable UUID sourceDocumentId, @AuthenticationPrincipal Jwt jwt) {
        return service.history("HEALER", actor(jwt), sourceType, sourceDocumentId);
    }

    @GetMapping("/customer/pdf-versions/{sourceType}/{sourceDocumentId}")
    public List<Map<String, Object>> customerHistory(@PathVariable String sourceType,
        @PathVariable UUID sourceDocumentId, @AuthenticationPrincipal Jwt jwt) {
        return service.history("CUSTOMER", actor(jwt), sourceType, sourceDocumentId);
    }

    @GetMapping("/admin/pdf-versions/{sourceType}/{sourceDocumentId}/{versionId}")
    public Map<String, Object> adminDetails(@PathVariable String sourceType,
        @PathVariable UUID sourceDocumentId, @PathVariable UUID versionId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.details("ADMIN", actor(jwt), sourceType, sourceDocumentId,
            versionId);
    }

    @GetMapping("/healer/pdf-versions/{sourceType}/{sourceDocumentId}/{versionId}")
    public Map<String, Object> healerDetails(@PathVariable String sourceType,
        @PathVariable UUID sourceDocumentId, @PathVariable UUID versionId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.details("HEALER", actor(jwt), sourceType, sourceDocumentId,
            versionId);
    }

    @GetMapping("/customer/pdf-versions/{sourceType}/{sourceDocumentId}/{versionId}")
    public Map<String, Object> customerDetails(@PathVariable String sourceType,
        @PathVariable UUID sourceDocumentId, @PathVariable UUID versionId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.details("CUSTOMER", actor(jwt), sourceType, sourceDocumentId,
            versionId);
    }

    @GetMapping(value = "/admin/pdf-versions/{sourceType}/{sourceDocumentId}/{versionId}/preview",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> adminPreview(@PathVariable String sourceType,
        @PathVariable UUID sourceDocumentId, @PathVariable UUID versionId,
        @AuthenticationPrincipal Jwt jwt) {
        return pdf("ADMIN", actor(jwt), sourceType, sourceDocumentId, versionId,
            "PREVIEW");
    }

    @GetMapping(value = "/healer/pdf-versions/{sourceType}/{sourceDocumentId}/{versionId}/preview",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> healerPreview(@PathVariable String sourceType,
        @PathVariable UUID sourceDocumentId, @PathVariable UUID versionId,
        @AuthenticationPrincipal Jwt jwt) {
        return pdf("HEALER", actor(jwt), sourceType, sourceDocumentId, versionId,
            "PREVIEW");
    }

    @GetMapping(value = "/customer/pdf-versions/{sourceType}/{sourceDocumentId}/{versionId}/preview",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> customerPreview(@PathVariable String sourceType,
        @PathVariable UUID sourceDocumentId, @PathVariable UUID versionId,
        @AuthenticationPrincipal Jwt jwt) {
        return pdf("CUSTOMER", actor(jwt), sourceType, sourceDocumentId, versionId,
            "PREVIEW");
    }

    @GetMapping(value = "/admin/pdf-versions/{sourceType}/{sourceDocumentId}/{versionId}/download",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> adminDownload(@PathVariable String sourceType,
        @PathVariable UUID sourceDocumentId, @PathVariable UUID versionId,
        @AuthenticationPrincipal Jwt jwt) {
        return pdf("ADMIN", actor(jwt), sourceType, sourceDocumentId, versionId,
            "DOWNLOAD");
    }

    @GetMapping(value = "/healer/pdf-versions/{sourceType}/{sourceDocumentId}/{versionId}/download",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> healerDownload(@PathVariable String sourceType,
        @PathVariable UUID sourceDocumentId, @PathVariable UUID versionId,
        @AuthenticationPrincipal Jwt jwt) {
        return pdf("HEALER", actor(jwt), sourceType, sourceDocumentId, versionId,
            "DOWNLOAD");
    }

    @GetMapping(value = "/customer/pdf-versions/{sourceType}/{sourceDocumentId}/{versionId}/download",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> customerDownload(@PathVariable String sourceType,
        @PathVariable UUID sourceDocumentId, @PathVariable UUID versionId,
        @AuthenticationPrincipal Jwt jwt) {
        return pdf("CUSTOMER", actor(jwt), sourceType, sourceDocumentId, versionId,
            "DOWNLOAD");
    }

    @PostMapping("/admin/pdf-versions/{sourceType}/{sourceDocumentId}/{versionId}/restore")
    public Map<String, Object> restore(@PathVariable String sourceType,
        @PathVariable UUID sourceDocumentId, @PathVariable UUID versionId,
        @Valid @RequestBody PdfRestoreRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.restore("ADMIN", actor(jwt), sourceType, sourceDocumentId,
            versionId, request.reason());
    }

    private ResponseEntity<byte[]> pdf(String role, UUID actorId, String sourceType,
        UUID sourceDocumentId, UUID versionId, String action) {
        byte[] bytes = service.pdf(role, actorId, sourceType, sourceDocumentId,
            versionId, action);
        boolean inline = "PREVIEW".equals(action);
        String disposition = (inline ? "inline" : "attachment")
            + "; filename=\"auralife-pdf-" + versionId + ".pdf\"";
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
            .header("X-Content-Type-Options", "nosniff")
            .contentType(MediaType.APPLICATION_PDF)
            .body(bytes);
    }

    private UUID actor(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
