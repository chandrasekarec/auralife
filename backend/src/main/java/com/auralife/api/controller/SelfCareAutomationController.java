package com.auralife.api.controller;

import com.auralife.api.dto.PublicFeedbackSubmitRequest;
import com.auralife.api.dto.FeedbackLinkRequest;
import com.auralife.api.dto.SelfCareCompletionRequest;
import com.auralife.api.dto.SelfCareRecommendationRequest;
import com.auralife.api.service.SelfCareAutomationService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class SelfCareAutomationController {
    private final SelfCareAutomationService service;

    public SelfCareAutomationController(SelfCareAutomationService service) {
        this.service = service;
    }

    @PostMapping("/healer/voice-feedback/{sessionId}/link")
    @PreAuthorize("hasRole('HEALER')")
    public Map<String, Object> feedbackLink(
        @PathVariable UUID sessionId,
        @Valid @RequestBody FeedbackLinkRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        if (request.caseEpisodeId() == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST,
                "Case episode ID is required.");
        }
        return service.createPublicFeedbackLink(sessionId, request.caseEpisodeId(),
            request.language(), UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/healer/self-care")
    @PreAuthorize("hasRole('HEALER')")
    public Map<String, Object> healerCreate(
        @Valid @RequestBody SelfCareRecommendationRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.createRecommendation(request, UUID.fromString(jwt.getSubject()), true);
    }

    @GetMapping("/healer/self-care")
    @PreAuthorize("hasRole('HEALER')")
    public List<Map<String, Object>> healerList(@AuthenticationPrincipal Jwt jwt) {
        return service.healerList(UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/healer/self-care/{id}/decision")
    @PreAuthorize("hasRole('HEALER')")
    public Map<String, Object> healerDecision(
        @PathVariable UUID id,
        @RequestParam boolean approve,
        @RequestParam(required = false) String comment,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.approveRecommendation(id, UUID.fromString(jwt.getSubject()),
            approve, comment);
    }

    @PatchMapping("/healer/self-care/{id}/status")
    @PreAuthorize("hasRole('HEALER')")
    public Map<String, Object> healerStatus(
        @PathVariable UUID id,
        @RequestParam String status,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.updateStatus(id, UUID.fromString(jwt.getSubject()), status);
    }

    @GetMapping("/customer/self-care")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<Map<String, Object>> customerList(@AuthenticationPrincipal Jwt jwt) {
        return service.customerList(UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/customer/self-care/{id}/completion")
    @PreAuthorize("hasRole('CUSTOMER')")
    public Map<String, Object> complete(
        @PathVariable UUID id,
        @Valid @RequestBody SelfCareCompletionRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.complete(id, UUID.fromString(jwt.getSubject()), request);
    }

    @GetMapping("/customer/self-care/summary")
    @PreAuthorize("hasRole('CUSTOMER')")
    public Map<String, Object> summary(@AuthenticationPrincipal Jwt jwt) {
        return service.customerSummary(UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/public/feedback/{token}/submit")
    public Map<String, Object> publicSubmit(
        @PathVariable String token,
        @Valid @RequestBody PublicFeedbackSubmitRequest request
    ) {
        return service.submitPublicFeedback(token, request);
    }
}
