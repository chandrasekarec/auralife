package com.auralife.api.controller;

import com.auralife.api.dto.FeedbackCorrectionRequest;
import com.auralife.api.service.CustomerVoiceFeedbackService;
import com.auralife.api.service.FeedbackCorrectionService;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/{scope:healer|lead}/voice-feedback")
@PreAuthorize("hasAnyRole('HEALER', 'LEAD_PRACTITIONER')")
public class PractitionerVoiceFeedbackController {
    private final CustomerVoiceFeedbackService service;
    private final FeedbackCorrectionService corrections;

    public PractitionerVoiceFeedbackController(CustomerVoiceFeedbackService service,
        FeedbackCorrectionService corrections) {
        this.service = service;
        this.corrections = corrections;
    }

    @GetMapping
    public Object list(@PathVariable String scope, @AuthenticationPrincipal Jwt jwt) {
        return service.practitionerRecords(userId(jwt), role(scope));
    }

    @GetMapping("/sessions")
    public Object sessions(@PathVariable String scope, @AuthenticationPrincipal Jwt jwt) {
        return service.eligiblePractitionerSessions(userId(jwt), role(scope));
    }

    @GetMapping("/{feedbackId}/audio")
    public ResponseEntity<byte[]> audio(@PathVariable String scope,
        @PathVariable UUID feedbackId, @AuthenticationPrincipal Jwt jwt) {
        Map<String, Object> result = service.practitionerAudio(feedbackId, userId(jwt), role(scope));
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "inline; filename=\"voice-feedback-" + feedbackId + "\"")
            .header("Cache-Control", "no-store")
            .header("X-Content-Type-Options", "nosniff")
            .contentType(MediaType.parseMediaType(String.valueOf(result.get("contentType"))))
            .body((byte[]) result.get("data"));
    }

    @PostMapping("/{feedbackId}/retry")
    public void retry(@PathVariable String scope, @PathVariable UUID feedbackId,
        @AuthenticationPrincipal Jwt jwt) {
        service.retryPractitioner(feedbackId, userId(jwt), role(scope));
    }

    @PatchMapping("/{feedbackId}/transcription")
    public Map<String, Object> correctTranscription(@PathVariable String scope,
        @PathVariable UUID feedbackId, @RequestBody FeedbackCorrectionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        UUID userId = userId(jwt);
        String role = role(scope);
        service.requirePractitionerAccess(feedbackId, userId, role);
        return corrections.correct(feedbackId, userId, request);
    }

    @DeleteMapping("/{feedbackId}")
    public void delete(@PathVariable String scope, @PathVariable UUID feedbackId,
        @AuthenticationPrincipal Jwt jwt) {
        service.deletePractitionerFeedback(feedbackId, userId(jwt), role(scope));
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static String role(String scope) {
        return switch (scope) {
            case "healer" -> "HEALER";
            case "lead" -> "LEAD_PRACTITIONER";
            default -> throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND);
        };
    }
}
