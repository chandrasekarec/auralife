package com.auralife.api.controller;

import com.auralife.api.dto.ApprovalDecisionRequest;
import com.auralife.api.dto.ApprovalPolicyRequest;
import com.auralife.api.dto.ApprovalReassignRequest;
import com.auralife.api.service.ApprovalWorkflowService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/approvals")
@PreAuthorize("hasAnyRole('ADMIN','LEAD_PRACTITIONER','REVIEWER')")
public class ApprovalWorkflowController {
    private final ApprovalWorkflowService service;

    public ApprovalWorkflowController(ApprovalWorkflowService service) {
        this.service = service;
    }

    @GetMapping("/queue")
    public Map<String, Object> queue(
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String recordType,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID caseId,
        @RequestParam(required = false) UUID submittedBy,
        @RequestParam(required = false) UUID assignedReviewer,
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
        return service.queue(UUID.fromString(jwt.getSubject()), status, recordType, customerId,
            caseId, submittedBy, assignedReviewer, priority, from, to, search,
            page, size, sort, direction);
    }

    @GetMapping("/{submissionId}")
    public Map<String, Object> detail(@PathVariable UUID submissionId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.detail(UUID.fromString(jwt.getSubject()), submissionId);
    }

    @PostMapping("/{submissionId}/start")
    public Map<String, Object> start(@PathVariable UUID submissionId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.startReview(submissionId, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/{submissionId}/decision")
    public Map<String, Object> decide(@PathVariable UUID submissionId,
        @Valid @RequestBody ApprovalDecisionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.decide(submissionId, UUID.fromString(jwt.getSubject()), request);
    }

    @PostMapping("/{submissionId}/reassign")
    @PreAuthorize("hasAnyRole('ADMIN','LEAD_PRACTITIONER')")
    public Map<String, Object> reassign(@PathVariable UUID submissionId,
        @Valid @RequestBody ApprovalReassignRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.reassign(submissionId, UUID.fromString(jwt.getSubject()), request);
    }

    @PostMapping("/{submissionId}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> cancel(@PathVariable UUID submissionId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.cancel(submissionId, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/policies")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String, Object>> policies() {
        return service.policies();
    }

    @GetMapping("/reviewers")
    @PreAuthorize("hasAnyRole('ADMIN','LEAD_PRACTITIONER')")
    public List<Map<String, Object>> reviewers() {
        return service.reviewers();
    }

    @PutMapping("/policies/{recordType}/{action}")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> upsertPolicy(@PathVariable String recordType,
        @PathVariable String action, @Valid @RequestBody ApprovalPolicyRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.upsertPolicy(recordType, action, request,
            UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/analytics")
    @PreAuthorize("hasAnyRole('ADMIN','LEAD_PRACTITIONER')")
    public Map<String, Object> analytics() {
        return service.analytics();
    }
}
