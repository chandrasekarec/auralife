package com.auralife.api.controller;

import com.auralife.api.dto.AttendanceRecordRequest;
import com.auralife.api.dto.MissedAppointmentDashboardResponse;
import com.auralife.api.dto.RescheduleRequestDecisionRequest;
import com.auralife.api.dto.RescheduleRequestResponse;
import com.auralife.api.service.MissedAppointmentService;
import com.auralife.api.service.RescheduleRequestService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/missed-appointments")
public class AdminMissedAppointmentController {
    private final MissedAppointmentService missedAppointmentService;
    private final RescheduleRequestService rescheduleRequestService;

    public AdminMissedAppointmentController(
        MissedAppointmentService missedAppointmentService,
        RescheduleRequestService rescheduleRequestService
    ) {
        this.missedAppointmentService = missedAppointmentService;
        this.rescheduleRequestService = rescheduleRequestService;
    }

    @GetMapping
    public MissedAppointmentDashboardResponse dashboard(
        @RequestParam LocalDate from,
        @RequestParam LocalDate to,
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String attendanceStatus,
        @RequestParam(required = false) String bookingType,
        @RequestParam(required = false) UUID healerId,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID caseId
    ) {
        return missedAppointmentService.dashboard(
            from, to, search, attendanceStatus, bookingType, healerId, customerId, caseId
        );
    }

    @PostMapping("/{appointmentId}/attendance")
    public MissedAppointmentDashboardResponse.AttendanceRecord recordAttendance(
        @PathVariable UUID appointmentId,
        @Valid @RequestBody AttendanceRecordRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return missedAppointmentService.recordAttendance(
            appointmentId, request, UUID.fromString(jwt.getSubject())
        );
    }

    @GetMapping("/reschedule-requests")
    public java.util.List<RescheduleRequestResponse> rescheduleRequests(
        @RequestParam(required = false) String status
    ) {
        return rescheduleRequestService.listAdminRequests(status);
    }

    @PostMapping("/reschedule-requests/{requestId}/decision")
    public RescheduleRequestResponse decideRescheduleRequest(
        @PathVariable UUID requestId,
        @Valid @RequestBody RescheduleRequestDecisionRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return rescheduleRequestService.decide(
            requestId, request, UUID.fromString(jwt.getSubject())
        );
    }
}
