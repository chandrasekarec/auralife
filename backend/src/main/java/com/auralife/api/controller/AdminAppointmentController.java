package com.auralife.api.controller;

import com.auralife.api.dto.AdminAppointmentResponse;
import com.auralife.api.dto.AppointmentStatusUpdateRequest;
import com.auralife.api.dto.BookingSlotReservationRequest;
import com.auralife.api.dto.BookingSlotReservationResponse;
import com.auralife.api.dto.CustomerProfileBookingRequest;
import com.auralife.api.dto.HealerReassignmentRequest;
import com.auralife.api.dto.PageResponse;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.service.AppointmentService;
import com.auralife.api.service.BookingAvailabilityService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/appointments")
public class AdminAppointmentController {
    private final AppointmentService appointmentService;
    private final BookingAvailabilityService availabilityService;

    public AdminAppointmentController(
        AppointmentService appointmentService,
        BookingAvailabilityService availabilityService
    ) {
        this.appointmentService = appointmentService;
        this.availabilityService = availabilityService;
    }

    @PostMapping("/reservations")
    public BookingSlotReservationResponse reserveSlot(
        @Valid @RequestBody BookingSlotReservationRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID.fromString(jwt.getSubject());
        return availabilityService.reserveSlot(
            request.healerId(),
            request.requestedStartAt(),
            request.durationMinutes(),
            request.sessionFormat()
        );
    }

    @DeleteMapping("/reservations/{reservationId}")
    public void cancelReservation(@PathVariable UUID reservationId) {
        availabilityService.cancelReservation(reservationId);
    }

    @PostMapping("/customer-profile")
    public AdminAppointmentResponse requestCustomerProfileBooking(
        @Valid @RequestBody CustomerProfileBookingRequest request,
        @RequestHeader("Idempotency-Key") String idempotencyKey,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return appointmentService.requestAdminCustomerProfileAppointment(
            request,
            idempotencyKey,
            UUID.fromString(jwt.getSubject())
        );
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
        if (request.status() == AppointmentStatus.NO_SHOW) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "ATTENDANCE_RECONCILIATION_REQUIRED",
                "Record a no-show through the attendance reconciliation workflow."
            );
        }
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
