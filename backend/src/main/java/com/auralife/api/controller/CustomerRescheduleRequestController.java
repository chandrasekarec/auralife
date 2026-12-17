package com.auralife.api.controller;

import com.auralife.api.dto.RescheduleRequestCreateRequest;
import com.auralife.api.dto.RescheduleRequestResponse;
import com.auralife.api.service.RescheduleRequestService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customer/appointments/{appointmentId}/reschedule-requests")
@PreAuthorize("hasRole('CUSTOMER')")
public class CustomerRescheduleRequestController {
    private final RescheduleRequestService requestService;

    public CustomerRescheduleRequestController(RescheduleRequestService requestService) {
        this.requestService = requestService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RescheduleRequestResponse create(
        @PathVariable UUID appointmentId,
        @Valid @RequestBody RescheduleRequestCreateRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return requestService.createCustomerRequest(
            appointmentId, UUID.fromString(jwt.getSubject()), request
        );
    }

    @GetMapping
    public List<RescheduleRequestResponse> list(
        @PathVariable UUID appointmentId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return requestService.customerRequests(
            appointmentId, UUID.fromString(jwt.getSubject())
        );
    }
}
