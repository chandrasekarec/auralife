package com.auralife.api.controller;

import com.auralife.api.dto.FeedbackCorrectionRequest;
import com.auralife.api.service.CustomerVoiceFeedbackService;
import com.auralife.api.service.FeedbackCorrectionService;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/customer/voice-feedback")
public class CustomerVoiceFeedbackController {
    private final CustomerVoiceFeedbackService service;
    private final FeedbackCorrectionService corrections;
    public CustomerVoiceFeedbackController(CustomerVoiceFeedbackService service,
        FeedbackCorrectionService corrections) {
        this.service=service;
        this.corrections=corrections;
    }

    @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String,Object> submit(@RequestParam UUID caseEpisodeId,@RequestParam UUID therapySessionId,
        @RequestParam String language,@RequestParam boolean consentAccepted,
        @RequestParam int durationSeconds,
        @RequestHeader("Idempotency-Key") String key,@RequestParam("audio") MultipartFile audio,
        @AuthenticationPrincipal Jwt jwt) {
        return service.submit(UUID.fromString(jwt.getSubject()),caseEpisodeId,therapySessionId,
            language,consentAccepted,durationSeconds,key,audio);
    }
    @GetMapping
    public Object own(@AuthenticationPrincipal Jwt jwt){return service.own(UUID.fromString(jwt.getSubject()));}
    @GetMapping("/sessions")
    public Object sessions(@AuthenticationPrincipal Jwt jwt){return service.eligibleSessions(UUID.fromString(jwt.getSubject()));}
    @GetMapping("/{feedbackId}/audio")
    public ResponseEntity<byte[]> audio(@PathVariable UUID feedbackId,@AuthenticationPrincipal Jwt jwt){
        Map<String,Object> result=service.customerAudio(feedbackId,UUID.fromString(jwt.getSubject()));
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"inline; filename=\"voice-feedback-"+feedbackId+"\"")
            .header("Cache-Control","no-store").header("X-Content-Type-Options","nosniff")
            .contentType(MediaType.parseMediaType(String.valueOf(result.get("contentType")))).body((byte[])result.get("data"));
    }
    @PostMapping("/{feedbackId}/retry")
    public void retry(@PathVariable UUID feedbackId,@AuthenticationPrincipal Jwt jwt){service.retry(UUID.fromString(jwt.getSubject()),feedbackId);}

    @PatchMapping("/{feedbackId}/transcription")
    public Map<String, Object> correctTranscription(@PathVariable UUID feedbackId,
        @RequestBody FeedbackCorrectionRequest request, @AuthenticationPrincipal Jwt jwt) {
        UUID userId=UUID.fromString(jwt.getSubject());
        service.requireCustomerAccess(feedbackId,userId);
        return corrections.correct(feedbackId,userId,request);
    }

    @DeleteMapping("/{feedbackId}")
    public void delete(@PathVariable UUID feedbackId,@AuthenticationPrincipal Jwt jwt) {
        service.deleteCustomerFeedback(feedbackId,UUID.fromString(jwt.getSubject()));
    }
}
