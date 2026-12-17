package com.auralife.api.controller;

import com.auralife.api.dto.FeedbackCorrectionRequest;
import com.auralife.api.dto.FeedbackCorrectionRestoreRequest;
import com.auralife.api.service.CustomerVoiceFeedbackService;
import com.auralife.api.service.FeedbackCorrectionService;
import com.auralife.api.service.AuditTrailService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/voice-feedback")
@PreAuthorize("hasRole('ADMIN')")
public class AdminVoiceFeedbackController {
    private final CustomerVoiceFeedbackService service;
    private final FeedbackCorrectionService corrections;
    private final AuditTrailService audit;

    public AdminVoiceFeedbackController(
        CustomerVoiceFeedbackService service,
        FeedbackCorrectionService corrections,
        AuditTrailService audit
    ) {
        this.service = service;
        this.corrections = corrections;
        this.audit = audit;
    }

    @GetMapping
    public List<Map<String, Object>> list(@AuthenticationPrincipal Jwt jwt) {
        List<Map<String, Object>> items = corrections.adminList();
        audit.record(UUID.fromString(jwt.getSubject()), "VOICE_FEEDBACK_LIST_ACCESSED",
            "VOICE_FEEDBACK", null, null, Map.of("recordCount", items.size()),
            null, "SUCCESS", null, null, null);
        return items;
    }

    @GetMapping("/{feedbackId}/history")
    public List<Map<String, Object>> history(
        @PathVariable UUID feedbackId,
        @RequestParam String type,
        @AuthenticationPrincipal Jwt jwt
    ) {
        List<Map<String, Object>> items = corrections.history(type, feedbackId);
        audit.record(UUID.fromString(jwt.getSubject()), "VOICE_FEEDBACK_CORRECTION_HISTORY_ACCESSED",
            "VOICE_FEEDBACK", feedbackId, null, Map.of("versionCount", items.size()),
            null, "SUCCESS", null, null, null);
        return items;
    }

    @PatchMapping({"/{feedbackId}/correction", "/{feedbackId}/transcription"})
    public Map<String, Object> correct(
        @PathVariable UUID feedbackId,
        @RequestBody FeedbackCorrectionRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return corrections.correct(feedbackId, UUID.fromString(jwt.getSubject()), request);
    }

    @PostMapping("/{feedbackId}/restore")
    public Map<String, Object> restore(
        @PathVariable UUID feedbackId,
        @RequestBody FeedbackCorrectionRestoreRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return corrections.restore(feedbackId, UUID.fromString(jwt.getSubject()), request);
    }

    @GetMapping("/{feedbackId}/audio")
    public ResponseEntity<byte[]> audio(@PathVariable UUID feedbackId,
        @AuthenticationPrincipal Jwt jwt) {
        Map<String,Object> result=service.adminAudio(feedbackId, UUID.fromString(jwt.getSubject()));
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=voice-feedback-"+feedbackId)
            .header("Cache-Control","no-store").header("X-Content-Type-Options","nosniff")
            .contentType(MediaType.parseMediaType(String.valueOf(result.get("contentType")))).body((byte[])result.get("data"));
    }

    @DeleteMapping("/{feedbackId}")
    public void delete(@PathVariable UUID feedbackId, @AuthenticationPrincipal Jwt jwt) {
        service.deleteAsAdmin(feedbackId, UUID.fromString(jwt.getSubject()));
    }
}
