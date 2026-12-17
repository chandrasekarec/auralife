package com.auralife.api.controller;

import com.auralife.api.dto.BeforeAfterReportApprovalRequest;
import com.auralife.api.service.BeforeAfterComparisonService;
import com.auralife.api.service.BeforeAfterComparisonService.AccessRole;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class BeforeAfterComparisonController {
    private final BeforeAfterComparisonService service;

    public BeforeAfterComparisonController(BeforeAfterComparisonService service) {
        this.service = service;
    }

    @GetMapping("/admin/comparisons/cases")
    public List<Map<String, Object>> adminCases() {
        return service.cases(null, AccessRole.ADMIN);
    }

    @GetMapping("/lead/comparisons/cases")
    public List<Map<String, Object>> leadCases(@AuthenticationPrincipal Jwt jwt) {
        return service.cases(userId(jwt), AccessRole.LEAD_PRACTITIONER);
    }

    @GetMapping("/healer/comparisons/cases")
    public List<Map<String, Object>> healerCases(@AuthenticationPrincipal Jwt jwt) {
        return service.cases(userId(jwt), AccessRole.HEALER);
    }

    @GetMapping("/customer/comparisons/cases")
    public List<Map<String, Object>> customerCases(@AuthenticationPrincipal Jwt jwt) {
        return service.cases(userId(jwt), AccessRole.CUSTOMER);
    }

    @GetMapping("/admin/comparisons/cases/{caseId}")
    public Map<String, Object> adminComparison(@PathVariable UUID caseId,
        @RequestParam(required = false) String beforeId,
        @RequestParam(required = false) String afterId) {
        return service.comparison(caseId, null, AccessRole.ADMIN, beforeId, afterId);
    }

    @GetMapping("/lead/comparisons/cases/{caseId}")
    public Map<String, Object> leadComparison(@PathVariable UUID caseId,
        @RequestParam(required = false) String beforeId,
        @RequestParam(required = false) String afterId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.comparison(caseId, userId(jwt), AccessRole.LEAD_PRACTITIONER,
            beforeId, afterId);
    }

    @PostMapping("/lead/comparisons/cases/{caseId}/approve-final-report")
    public Map<String, Object> approveFinalReport(@PathVariable UUID caseId,
        @Valid @RequestBody BeforeAfterReportApprovalRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.approveFinalReport(caseId, userId(jwt),
            request.beforeId(), request.afterId());
    }

    @GetMapping("/healer/comparisons/cases/{caseId}")
    public Map<String, Object> healerComparison(@PathVariable UUID caseId,
        @RequestParam(required = false) String beforeId,
        @RequestParam(required = false) String afterId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.comparison(caseId, userId(jwt), AccessRole.HEALER,
            beforeId, afterId);
    }

    @GetMapping("/customer/comparisons/cases/{caseId}")
    public Map<String, Object> customerComparison(@PathVariable UUID caseId,
        @RequestParam(required = false) String beforeId,
        @RequestParam(required = false) String afterId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.comparison(caseId, userId(jwt), AccessRole.CUSTOMER,
            beforeId, afterId);
    }

    @GetMapping(value = "/admin/comparisons/cases/{caseId}/report",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> adminReport(@PathVariable UUID caseId,
        @RequestParam(required = false) String beforeId,
        @RequestParam(required = false) String afterId,
        @RequestParam(defaultValue = "EN") String language,
        @AuthenticationPrincipal Jwt jwt) {
        return report(caseId, userId(jwt), AccessRole.ADMIN, beforeId, afterId, language);
    }

    @GetMapping(value = "/lead/comparisons/cases/{caseId}/report",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> leadReport(@PathVariable UUID caseId,
        @RequestParam(required = false) String beforeId,
        @RequestParam(required = false) String afterId,
        @RequestParam(defaultValue = "EN") String language,
        @AuthenticationPrincipal Jwt jwt) {
        return report(caseId, userId(jwt), AccessRole.LEAD_PRACTITIONER,
            beforeId, afterId, language);
    }

    @GetMapping(value = "/healer/comparisons/cases/{caseId}/report",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> healerReport(@PathVariable UUID caseId,
        @RequestParam(required = false) String beforeId,
        @RequestParam(required = false) String afterId,
        @RequestParam(defaultValue = "EN") String language,
        @AuthenticationPrincipal Jwt jwt) {
        return report(caseId, userId(jwt), AccessRole.HEALER, beforeId, afterId, language);
    }

    @GetMapping(value = "/customer/comparisons/cases/{caseId}/report",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> customerReport(@PathVariable UUID caseId,
        @RequestParam(required = false) String beforeId,
        @RequestParam(required = false) String afterId,
        @RequestParam(defaultValue = "EN") String language,
        @AuthenticationPrincipal Jwt jwt) {
        return report(caseId, userId(jwt), AccessRole.CUSTOMER,
            beforeId, afterId, language);
    }

    private ResponseEntity<byte[]> report(UUID caseId, UUID actorId, AccessRole role,
        String beforeId, String afterId, String language) {
        byte[] pdf = service.report(caseId, actorId, role, beforeId, afterId, language);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"auralife-comparison-" + caseId + ".pdf\"")
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .header("X-Content-Type-Options", "nosniff")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
