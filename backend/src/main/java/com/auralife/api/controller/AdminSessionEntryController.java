package com.auralife.api.controller;

import com.auralife.api.dto.AdminSessionEntryCorrectionRequest;
import com.auralife.api.dto.AdminSessionReopenRequest;
import com.auralife.api.service.AdminSessionEntryService;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/sessions/{sessionId}")
public class AdminSessionEntryController {
    private final AdminSessionEntryService service;

    public AdminSessionEntryController(AdminSessionEntryService service) {
        this.service = service;
    }

    @GetMapping("/entry")
    public Map<String, Object> entry(@PathVariable UUID sessionId) {
        return service.entry(sessionId);
    }

    @PutMapping("/entry")
    public Map<String, Object> correct(@PathVariable UUID sessionId,
        @Valid @RequestBody AdminSessionEntryCorrectionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.correct(sessionId, request, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/reopen")
    public Map<String, Object> reopen(@PathVariable UUID sessionId,
        @Valid @RequestBody AdminSessionReopenRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.reopen(sessionId, request, UUID.fromString(jwt.getSubject()));
    }
}
