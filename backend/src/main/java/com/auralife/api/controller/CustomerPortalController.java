package com.auralife.api.controller;

import com.auralife.api.dto.CustomerPortalFeedbackRequest;
import com.auralife.api.dto.CustomerPortalSupportRequest;
import com.auralife.api.dto.CustomerProfileChangeRequest;
import com.auralife.api.service.CustomerPortalService;
import com.auralife.api.service.ProgressTrackingService;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customer/portal")
@PreAuthorize("hasRole('CUSTOMER')")
public class CustomerPortalController {
    private final CustomerPortalService portal;
    private final ProgressTrackingService progress;

    public CustomerPortalController(CustomerPortalService portal,
        ProgressTrackingService progress) {
        this.portal = portal;
        this.progress = progress;
    }

    @GetMapping
    public Map<String, Object> overview(@AuthenticationPrincipal Jwt jwt) {
        return portal.overview(userId(jwt));
    }

    @GetMapping(value="/invoices/{invoiceId}/pdf",produces=MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> invoicePdf(@PathVariable UUID invoiceId,
        @AuthenticationPrincipal Jwt jwt) {
        byte[] pdf=portal.invoicePdf(userId(jwt),invoiceId);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"invoice-"+invoiceId+".pdf\"")
            .contentType(MediaType.APPLICATION_PDF).body(pdf);
    }

    @GetMapping(value="/payments/{paymentId}/receipt.pdf",produces=MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> receiptPdf(@PathVariable UUID paymentId,
        @AuthenticationPrincipal Jwt jwt) {
        byte[] pdf=portal.receiptPdf(userId(jwt),paymentId);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"receipt-"+paymentId+".pdf\"")
            .contentType(MediaType.APPLICATION_PDF).body(pdf);
    }

    @GetMapping("/cases/{caseId}/progress")
    public Map<String, Object> caseProgress(
        @PathVariable UUID caseId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return progress.customerProgress(userId(jwt), caseId);
    }

    @GetMapping(value="/cases/{caseId}/progress/report",produces=MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> progressReport(@PathVariable UUID caseId,
        @org.springframework.web.bind.annotation.RequestParam(defaultValue="EN") String language,
        @AuthenticationPrincipal Jwt jwt) {
        byte[] report=progress.customerReportPdf(userId(jwt),caseId,language);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"case-progress-"+caseId+".pdf\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(report);
    }

    @PostMapping("/support")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createSupportRequest(
        @Valid @RequestBody CustomerPortalSupportRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return portal.createSupportRequest(userId(jwt), request);
    }

    @GetMapping("/support")
    public java.util.List<Map<String, Object>> supportRequests(@AuthenticationPrincipal Jwt jwt) {
        return portal.supportRequests(userId(jwt));
    }

    @PostMapping("/profile-change-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createProfileChangeRequest(
        @Valid @RequestBody CustomerProfileChangeRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return portal.createProfileChangeRequest(userId(jwt), request);
    }

    @PostMapping("/feedback")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> submitFeedback(
        @Valid @RequestBody CustomerPortalFeedbackRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return portal.submitFeedback(userId(jwt), request);
    }

    @PostMapping("/notifications/{notificationId}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markNotificationRead(
        @PathVariable UUID notificationId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        portal.markNotificationRead(userId(jwt), notificationId);
    }

    private UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
