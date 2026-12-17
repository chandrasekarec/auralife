package com.auralife.api.controller;

import com.auralife.api.dto.FreeTrialBookingRequest;
import com.auralife.api.service.FreeTrialBookingService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/free-trials")
public class AdminFreeTrialController {
    private final FreeTrialBookingService service;

    public AdminFreeTrialController(FreeTrialBookingService service) { this.service = service; }

    @GetMapping("/eligibility")
    public boolean eligibility(@RequestParam UUID customerId) {
        return service.eligibilityUsed(customerId);
    }

    @GetMapping("/settings")
    public Map<String, Integer> settings() {
        return Map.of("durationMinutes", service.durationMinutes());
    }

    @GetMapping("/availability")
    public List<com.auralife.api.dto.AvailableDateResponse> availability(
        @RequestParam LocalDate from,
        @RequestParam LocalDate to,
        @RequestParam(required = false) UUID healerId
    ) {
        return service.availability(healerId, from, to);
    }

    @GetMapping("/analytics")
    public Map<String, Long> analytics() {
        return service.analytics();
    }

    @PostMapping
    public Map<String, Object> create(
        @Valid @RequestBody FreeTrialBookingRequest request,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.create(request.customerId(), request.caseId(), request.scheduledStartAt(),
            request.sessionFormat(), request.healerId(), request.language(), request.primaryConcern(),
            request.specialInstructions(), request.overrideReason(), UUID.fromString(jwt.getSubject()), idempotencyKey);
    }
}
