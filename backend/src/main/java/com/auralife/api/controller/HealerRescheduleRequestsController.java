package com.auralife.api.controller;

import com.auralife.api.dto.RescheduleRequestResponse;
import com.auralife.api.service.RescheduleRequestService;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/healer/reschedule-requests")
@PreAuthorize("hasRole('HEALER')")
public class HealerRescheduleRequestsController {
    private final RescheduleRequestService requestService;

    public HealerRescheduleRequestsController(RescheduleRequestService requestService) {
        this.requestService = requestService;
    }

    @GetMapping
    public List<RescheduleRequestResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return requestService.healerAllRequests(UUID.fromString(jwt.getSubject()));
    }
}
