package com.auralife.api.controller;

import com.auralife.api.service.ClinicalDocumentationService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ClinicalDocumentationReviewController {
    private final ClinicalDocumentationService service;

    public ClinicalDocumentationReviewController(ClinicalDocumentationService service) {
        this.service = service;
    }

    @GetMapping("/lead/clinical-documentation/cases/{caseId}")
    public Map<String, Object> leadDetail(@PathVariable UUID caseId) {
        return service.reviewCase(caseId);
    }

    @PostMapping("/lead/clinical-documentation/cases/{caseId}/records/{recordId}/approve")
    public Map<String, Object> leadApprove(@PathVariable UUID caseId,
        @PathVariable UUID recordId, @AuthenticationPrincipal Jwt jwt) {
        return service.approve(caseId, recordId, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/admin/clinical-documentation/cases/{caseId}")
    public Map<String, Object> adminDetail(@PathVariable UUID caseId) {
        return service.reviewCase(caseId);
    }

    @PostMapping("/admin/clinical-documentation/cases/{caseId}/records/{recordId}/approve")
    public Map<String, Object> adminApprove(@PathVariable UUID caseId,
        @PathVariable UUID recordId, @AuthenticationPrincipal Jwt jwt) {
        return service.approve(caseId, recordId, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping(value = {
        "/lead/clinical-documentation/cases/{caseId}/reports/{reportType}",
        "/admin/clinical-documentation/cases/{caseId}/reports/{reportType}"
    }, produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> report(@PathVariable UUID caseId,
        @PathVariable String reportType,
        @RequestParam(required = false) UUID sessionId) {
        byte[] pdf = service.reviewReportPdf(caseId, reportType, sessionId);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"auralife-" + reportType.toLowerCase() + "-"
                    + caseId + ".pdf\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf);
    }
}
