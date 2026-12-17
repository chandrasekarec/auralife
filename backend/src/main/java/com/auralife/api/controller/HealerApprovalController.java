package com.auralife.api.controller;

import com.auralife.api.dto.ApprovalSubmitRequest;
import com.auralife.api.service.ApprovalWorkflowService;
import com.auralife.api.service.SessionReportService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping("/api/v1/healer/approvals")
@PreAuthorize("hasRole('HEALER')")
public class HealerApprovalController {
    private final ApprovalWorkflowService service;
    private final SessionReportService sessionReports;

    public HealerApprovalController(ApprovalWorkflowService service,
        SessionReportService sessionReports) {
        this.service = service;
        this.sessionReports = sessionReports;
    }

    @PostMapping
    public Map<String, Object> submit(@Valid @RequestBody ApprovalSubmitRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.submit(request, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/drafts")
    public Map<String, Object> saveDraft(@Valid @RequestBody ApprovalSubmitRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.saveDraft(request, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/drafts/{submissionId}/submit")
    public Map<String, Object> submitDraft(@PathVariable UUID submissionId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.submitDraft(submissionId, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/queue")
    public Map<String, Object> queue(
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String recordType,
        @RequestParam(required = false) String priority,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String search,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @RequestParam(defaultValue = "submittedAt") String sort,
        @RequestParam(defaultValue = "DESC") String direction,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.healerQueue(UUID.fromString(jwt.getSubject()), status, recordType,
            priority, from, to, search, page, size, sort, direction);
    }

    @PostMapping("/{submissionId}/resubmit")
    public Map<String, Object> resubmit(@PathVariable UUID submissionId,
        @RequestBody Map<String, Object> payload, @AuthenticationPrincipal Jwt jwt) {
        return service.resubmit(submissionId, UUID.fromString(jwt.getSubject()), payload);
    }

    @GetMapping("/{submissionId}")
    public Map<String, Object> detail(@PathVariable UUID submissionId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.detail(UUID.fromString(jwt.getSubject()), submissionId);
    }

    @PostMapping("/{submissionId}/withdraw")
    public Map<String, Object> withdraw(@PathVariable UUID submissionId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.withdraw(submissionId, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/sessions/{appointmentId}/report")
    public Map<String, Object> submitSessionReport(@PathVariable UUID appointmentId,
        @RequestBody Map<String, Object> payload, @AuthenticationPrincipal Jwt jwt) {
        return sessionReports.submitForHealer(UUID.fromString(jwt.getSubject()),
            appointmentId, payload);
    }

    @PostMapping("/sessions/{appointmentId}/report/draft")
    public Map<String, Object> saveSessionReportDraft(@PathVariable UUID appointmentId,
        @RequestBody Map<String, Object> payload, @AuthenticationPrincipal Jwt jwt) {
        return sessionReports.saveDraftForHealer(UUID.fromString(jwt.getSubject()),
            appointmentId, payload);
    }
}
