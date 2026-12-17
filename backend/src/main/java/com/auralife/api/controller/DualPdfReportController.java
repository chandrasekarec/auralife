package com.auralife.api.controller;

import com.auralife.api.dto.DualReportDecisionRequest;
import com.auralife.api.service.DualPdfReportService;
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
public class DualPdfReportController {
    private final DualPdfReportService service;

    public DualPdfReportController(DualPdfReportService service) {
        this.service = service;
    }

    @GetMapping("/healer/dual-reports/cases")
    public List<Map<String, Object>> healerCases(@AuthenticationPrincipal Jwt jwt) {
        return service.cases("HEALER", actor(jwt));
    }

    @GetMapping("/lead/dual-reports/cases")
    public List<Map<String, Object>> leadCases(@AuthenticationPrincipal Jwt jwt) {
        return service.cases("LEAD_PRACTITIONER", actor(jwt));
    }

    @GetMapping("/admin/dual-reports/cases")
    public List<Map<String, Object>> adminCases(@AuthenticationPrincipal Jwt jwt) {
        return service.cases("ADMIN", actor(jwt));
    }

    @GetMapping("/customer/dual-reports/cases")
    public List<Map<String, Object>> customerCases(@AuthenticationPrincipal Jwt jwt) {
        return service.cases("CUSTOMER", actor(jwt));
    }

    @GetMapping("/healer/dual-reports/cases/{caseId}/status")
    public Map<String, Object> healerStatus(@PathVariable UUID caseId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.status("HEALER", actor(jwt), caseId);
    }

    @GetMapping("/lead/dual-reports/cases/{caseId}/status")
    public Map<String, Object> leadStatus(@PathVariable UUID caseId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.status("LEAD_PRACTITIONER", actor(jwt), caseId);
    }

    @GetMapping("/admin/dual-reports/cases/{caseId}/status")
    public Map<String, Object> adminStatus(@PathVariable UUID caseId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.status("ADMIN", actor(jwt), caseId);
    }

    @GetMapping("/customer/dual-reports/cases/{caseId}/status")
    public Map<String, Object> customerStatus(@PathVariable UUID caseId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.status("CUSTOMER", actor(jwt), caseId);
    }

    @PostMapping("/healer/dual-reports/cases/{caseId}/reports/{reportType}/generate")
    public Map<String, Object> healerGenerate(@PathVariable UUID caseId,
        @PathVariable String reportType, @AuthenticationPrincipal Jwt jwt) {
        return service.generate("HEALER", actor(jwt), caseId, reportType);
    }

    @PostMapping("/lead/dual-reports/cases/{caseId}/reports/{reportType}/generate")
    public Map<String, Object> leadGenerate(@PathVariable UUID caseId,
        @PathVariable String reportType, @AuthenticationPrincipal Jwt jwt) {
        return service.generate("LEAD_PRACTITIONER", actor(jwt), caseId, reportType);
    }

    @PostMapping("/admin/dual-reports/cases/{caseId}/reports/{reportType}/generate")
    public Map<String, Object> adminGenerate(@PathVariable UUID caseId,
        @PathVariable String reportType, @AuthenticationPrincipal Jwt jwt) {
        return service.generate("ADMIN", actor(jwt), caseId, reportType);
    }

    @PostMapping("/healer/dual-reports/cases/{caseId}/reports/{reportType}/{reportId}/submit")
    public Map<String, Object> submit(@PathVariable UUID caseId,
        @PathVariable String reportType, @PathVariable UUID reportId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.submit("HEALER", actor(jwt), caseId, reportId, reportType);
    }

    @PostMapping("/lead/dual-reports/cases/{caseId}/reports/{reportType}/{reportId}/review")
    public Map<String, Object> review(@PathVariable UUID caseId,
        @PathVariable String reportType, @PathVariable UUID reportId,
        @Valid @RequestBody(required = false) DualReportDecisionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.review("LEAD_PRACTITIONER", actor(jwt), caseId, reportId,
            reportType, request == null ? null : request.comment());
    }

    @PostMapping("/lead/dual-reports/cases/{caseId}/reports/{reportType}/{reportId}/approve")
    public Map<String, Object> approve(@PathVariable UUID caseId,
        @PathVariable String reportType, @PathVariable UUID reportId,
        @Valid @RequestBody(required = false) DualReportDecisionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.approve("LEAD_PRACTITIONER", actor(jwt), caseId, reportId,
            reportType, request == null ? null : request.comment());
    }

    @PostMapping("/lead/dual-reports/cases/{caseId}/reports/{reportType}/{reportId}/return")
    public Map<String, Object> returnForCorrection(@PathVariable UUID caseId,
        @PathVariable String reportType, @PathVariable UUID reportId,
        @Valid @RequestBody DualReportDecisionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.returnForCorrection("LEAD_PRACTITIONER", actor(jwt), caseId,
            reportId, reportType, request.comment());
    }

    @GetMapping(value = "/healer/dual-reports/cases/{caseId}/reports/{reportType}/{reportId}/preview",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> healerPreview(@PathVariable UUID caseId,
        @PathVariable String reportType, @PathVariable UUID reportId,
        @AuthenticationPrincipal Jwt jwt) {
        return pdf("HEALER", actor(jwt), caseId, reportType, reportId, "PREVIEW");
    }

    @GetMapping(value = "/healer/dual-reports/cases/{caseId}/reports/{reportType}/{reportId}/download",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> healerDownload(@PathVariable UUID caseId,
        @PathVariable String reportType, @PathVariable UUID reportId,
        @AuthenticationPrincipal Jwt jwt) {
        return pdf("HEALER", actor(jwt), caseId, reportType, reportId, "DOWNLOAD");
    }

    @GetMapping(value = "/lead/dual-reports/cases/{caseId}/reports/{reportType}/{reportId}/preview",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> leadPreview(@PathVariable UUID caseId,
        @PathVariable String reportType, @PathVariable UUID reportId,
        @AuthenticationPrincipal Jwt jwt) {
        return pdf("LEAD_PRACTITIONER", actor(jwt), caseId, reportType, reportId, "PREVIEW");
    }

    @GetMapping(value = "/lead/dual-reports/cases/{caseId}/reports/{reportType}/{reportId}/download",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> leadDownload(@PathVariable UUID caseId,
        @PathVariable String reportType, @PathVariable UUID reportId,
        @AuthenticationPrincipal Jwt jwt) {
        return pdf("LEAD_PRACTITIONER", actor(jwt), caseId, reportType, reportId, "DOWNLOAD");
    }

    @GetMapping(value = "/admin/dual-reports/cases/{caseId}/reports/{reportType}/{reportId}/preview",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> adminPreview(@PathVariable UUID caseId,
        @PathVariable String reportType, @PathVariable UUID reportId,
        @AuthenticationPrincipal Jwt jwt) {
        return pdf("ADMIN", actor(jwt), caseId, reportType, reportId, "PREVIEW");
    }

    @GetMapping(value = "/admin/dual-reports/cases/{caseId}/reports/{reportType}/{reportId}/download",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> adminDownload(@PathVariable UUID caseId,
        @PathVariable String reportType, @PathVariable UUID reportId,
        @AuthenticationPrincipal Jwt jwt) {
        return pdf("ADMIN", actor(jwt), caseId, reportType, reportId, "DOWNLOAD");
    }

    @GetMapping(value = "/customer/dual-reports/cases/{caseId}/report/preview",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> customerPreview(@PathVariable UUID caseId,
        @AuthenticationPrincipal Jwt jwt) {
        return customerPdf(actor(jwt), caseId, "PREVIEW");
    }

    @GetMapping(value = "/customer/dual-reports/cases/{caseId}/report/download",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> customerDownload(@PathVariable UUID caseId,
        @AuthenticationPrincipal Jwt jwt) {
        return customerPdf(actor(jwt), caseId, "DOWNLOAD");
    }

    private ResponseEntity<byte[]> pdf(String role, UUID actorId, UUID caseId,
        String reportType, UUID reportId, String action) {
        byte[] bytes = service.pdf(role, actorId, caseId, reportId, reportType, action);
        return response(bytes, reportType.toLowerCase(), caseId,
            "PREVIEW".equals(action));
    }

    private ResponseEntity<byte[]> customerPdf(UUID actorId, UUID caseId,
        String action) {
        byte[] bytes = service.customerPdf(actorId, caseId, action);
        return response(bytes, "customer", caseId, "PREVIEW".equals(action));
    }

    private ResponseEntity<byte[]> response(byte[] bytes, String type, UUID caseId,
        boolean inline) {
        String disposition = (inline ? "inline" : "attachment")
            + "; filename=\"auralife-" + type + "-" + caseId + ".pdf\"";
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
