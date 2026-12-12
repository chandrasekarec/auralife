package com.auralife.api.controller;

import com.auralife.api.dto.AdminAppointmentResponse;
import com.auralife.api.dto.AppointmentStatusUpdateRequest;
import com.auralife.api.dto.HealerReassignmentRequest;
import com.auralife.api.dto.PageResponse;
import com.auralife.api.service.AppointmentService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/appointments")
public class AdminAppointmentController {
    private final AppointmentService appointmentService;

    public AdminAppointmentController(AppointmentService appointmentService) {
        this.appointmentService = appointmentService;
    }

    @GetMapping
    public PageResponse<AdminAppointmentResponse> list(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return appointmentService.listAdminAppointments(page, size);
    }

    @PatchMapping("/{appointmentId}/status")
    public AdminAppointmentResponse updateStatus(
        @PathVariable UUID appointmentId,
        @Valid @RequestBody AppointmentStatusUpdateRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return appointmentService.updateStatus(
            appointmentId,
            request,
            UUID.fromString(jwt.getSubject())
        );
    }
    
    @PatchMapping("/{appointmentId}/reassign")
    public AdminAppointmentResponse reassignHealer(
        @PathVariable UUID appointmentId,
        @Valid @RequestBody HealerReassignmentRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return appointmentService.reassignHealer(
            appointmentId,
            request,
            UUID.fromString(jwt.getSubject())
        );
    }
}
