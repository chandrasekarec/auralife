package com.auralife.api.controller;

import com.auralife.api.dto.HealingPlanFrequencyRequest;
import com.auralife.api.dto.HealingPlanMonthRequest;
import com.auralife.api.dto.HealingPlanPaymentRequest;
import com.auralife.api.dto.HealingPlanPaymentResponse;
import com.auralife.api.dto.HealingPlanPaymentVerificationRequest;
import com.auralife.api.dto.HealingPlanResponse;
import com.auralife.api.dto.HealingPlanScheduleRequest;
import com.auralife.api.dto.HealingPlanScheduleBatchRequest;
import com.auralife.api.dto.HealingPlanSessionResponse;
import com.auralife.api.dto.HealingPlanStatusRequest;
import com.auralife.api.dto.HealingPlanUpsertRequest;
import com.auralife.api.dto.MaintenanceTransitionRequest;
import com.auralife.api.service.HealingPlanService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/healing-plans")
public class AdminHealingPlanController {
    private final HealingPlanService healingPlanService;

    public AdminHealingPlanController(HealingPlanService healingPlanService) {
        this.healingPlanService = healingPlanService;
    }

    @GetMapping
    public List<HealingPlanResponse> list() {
        return healingPlanService.list();
    }

    @GetMapping("/customers/{customerId}")
    public HealingPlanResponse getByCustomer(@PathVariable UUID customerId) {
        return healingPlanService.getByCustomer(customerId);
    }

    @PutMapping("/customers/{customerId}")
    public HealingPlanResponse upsert(
        @PathVariable UUID customerId,
        @Valid @RequestBody HealingPlanUpsertRequest request
    ) {
        return healingPlanService.upsert(customerId, request);
    }

    @PatchMapping("/{planId}/frequency")
    public HealingPlanResponse updateFrequency(
        @PathVariable UUID planId,
        @Valid @RequestBody HealingPlanFrequencyRequest request
    ) {
        return healingPlanService.updateFrequency(planId, request);
    }

    @PostMapping("/{planId}/payments")
    public HealingPlanPaymentResponse createPayment(
        @PathVariable UUID planId,
        @Valid @RequestBody HealingPlanPaymentRequest request
    ) {
        return healingPlanService.createPayment(planId, request);
    }

    @PostMapping("/{planId}/payments/{paymentId}/verify")
    public HealingPlanResponse verifyPayment(
        @PathVariable UUID planId,
        @PathVariable UUID paymentId,
        @Valid @RequestBody HealingPlanPaymentVerificationRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return healingPlanService.verifyPayment(
            planId,
            paymentId,
            request,
            UUID.fromString(jwt.getSubject())
        );
    }

    @PostMapping("/{planId}/maintenance")
    public HealingPlanResponse transitionToMaintenance(
        @PathVariable UUID planId,
        @Valid @RequestBody MaintenanceTransitionRequest request
    ) {
        return healingPlanService.transitionToMaintenance(planId, request);
    }

    @PostMapping("/{planId}/months")
    public List<HealingPlanSessionResponse> createPendingMonth(
        @PathVariable UUID planId,
        @Valid @RequestBody HealingPlanMonthRequest request
    ) {
        return healingPlanService.createPendingMonth(planId, request);
    }

    @GetMapping("/{planId}/sessions")
    public List<HealingPlanSessionResponse> sessions(@PathVariable UUID planId) {
        return healingPlanService.sessions(planId);
    }

    @PatchMapping("/{planId}/sessions/{sessionId}/schedule")
    public HealingPlanSessionResponse schedule(
        @PathVariable UUID planId,
        @PathVariable UUID sessionId,
        @Valid @RequestBody HealingPlanScheduleRequest request
    ) {
        return healingPlanService.schedule(planId, sessionId, request);
    }

    @PostMapping("/{planId}/sessions/auto-schedule")
    public List<HealingPlanSessionResponse> autoSchedule(
        @PathVariable UUID planId,
        @Valid @RequestBody HealingPlanScheduleRequest request
    ) {
        return healingPlanService.autoSchedule(planId, request);
    }

    @PatchMapping("/{planId}/sessions/schedule-all")
    public List<HealingPlanSessionResponse> scheduleAll(
        @PathVariable UUID planId,
        @Valid @RequestBody HealingPlanScheduleBatchRequest request
    ) {
        return healingPlanService.scheduleAll(planId, request);
    }

    @PatchMapping("/{planId}/sessions/{sessionId}/reschedule")
    public HealingPlanSessionResponse reschedule(
        @PathVariable UUID planId,
        @PathVariable UUID sessionId,
        @Valid @RequestBody HealingPlanScheduleRequest request
    ) {
        return healingPlanService.reschedule(planId, sessionId, request);
    }

    @PatchMapping("/{planId}/sessions/{sessionId}/status")
    public HealingPlanSessionResponse updateStatus(
        @PathVariable UUID planId,
        @PathVariable UUID sessionId,
        @Valid @RequestBody HealingPlanStatusRequest request
    ) {
        return healingPlanService.updateStatus(planId, sessionId, request);
    }
}
