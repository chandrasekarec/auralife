package com.auralife.api.controller;

import com.auralife.api.dto.CommunicationFollowUpRequest;
import com.auralife.api.dto.CommunicationPreferencesRequest;
import com.auralife.api.service.CommunicationCentreService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CommunicationAccessController {
    private final CommunicationCentreService communication;

    public CommunicationAccessController(CommunicationCentreService communication) {
        this.communication = communication;
    }

    @GetMapping("/lead/communication-centre/history")
    @PreAuthorize("hasRole('LEAD_PRACTITIONER')")
    public Map<String, Object> leadHistory(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String channel,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String search
    ) {
        return communication.history("LEAD", null, null, from, to, channel,
            status, null, null, null, null, null, search, page, size);
    }

    @GetMapping("/api/v1/healer/communication-centre/history")
    @PreAuthorize("hasRole('HEALER')")
    public Map<String, Object> healerHistory(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String channel,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String search,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return communication.history("HEALER", UUID.fromString(jwt.getSubject()),
            null, from, to, channel, status, null, null, null, null, null,
            search, page, size);
    }

    @PostMapping("/api/v1/healer/communication-centre/follow-up")
    @PreAuthorize("hasRole('HEALER')")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> healerFollowUp(
        @Valid @RequestBody CommunicationFollowUpRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return communication.requestFollowUp(UUID.fromString(jwt.getSubject()), request);
    }

    @GetMapping("/api/v1/customer/communication-centre/history")
    @PreAuthorize("hasRole('CUSTOMER')")
    public Map<String, Object> customerHistory(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return communication.history("CUSTOMER", UUID.fromString(jwt.getSubject()),
            null, null, null, null, null, null, null, null, null, null,
            null, page, size);
    }

    @GetMapping("/api/v1/customer/communication-centre/preferences")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<Map<String, Object>> customerPreferences(
        @AuthenticationPrincipal Jwt jwt
    ) {
        return communication.preferences(UUID.fromString(jwt.getSubject()));
    }

    @PatchMapping("/api/v1/customer/communication-centre/preferences")
    @PreAuthorize("hasRole('CUSTOMER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateCustomerPreferences(
        @Valid @RequestBody CommunicationPreferencesRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        communication.updatePreferences(UUID.fromString(jwt.getSubject()), request);
    }
}
