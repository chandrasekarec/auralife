package com.auralife.api.controller;

import com.auralife.api.dto.AppointmentConfirmationResponse;
import com.auralife.api.dto.BookingStatusRequest;
import com.auralife.api.dto.BookingStatusResponse;
import com.auralife.api.dto.CampBookingRequest;
import com.auralife.api.dto.GuestAppointmentRequest;
import com.auralife.api.dto.PageResponse;
import com.auralife.api.dto.AdminAppointmentResponse;
import com.auralife.api.service.AppointmentService;
import com.auralife.api.service.HealingCampService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/appointments")
public class AppointmentController {
    private final AppointmentService appointmentService;
    private final HealingCampService healingCampService;

    public AppointmentController(
        AppointmentService appointmentService,
        HealingCampService healingCampService
    ) {
        this.appointmentService = appointmentService;
        this.healingCampService = healingCampService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AppointmentConfirmationResponse requestGuestAppointment(
        @Valid @RequestBody GuestAppointmentRequest request,
        @RequestHeader("Idempotency-Key") String idempotencyKey
    ) {
        return appointmentService.requestGuestAppointment(request, idempotencyKey);
    }

    @PostMapping("/camp")
    @ResponseStatus(HttpStatus.CREATED)
    public AppointmentConfirmationResponse requestCampAppointment(
        @Valid @RequestBody CampBookingRequest request,
        @RequestHeader("Idempotency-Key") String idempotencyKey,
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID userId = jwt == null ? null : UUID.fromString(jwt.getSubject());
        return healingCampService.book(request, idempotencyKey, userId);
    }

    @PostMapping("/status")
    public BookingStatusResponse bookingStatus(@Valid @RequestBody BookingStatusRequest request) {
        return appointmentService.getGuestBookingStatus(request);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('CUSTOMER')")
    public PageResponse<AdminAppointmentResponse> mine(
        @AuthenticationPrincipal Jwt jwt,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return appointmentService.listCustomerAppointments(UUID.fromString(jwt.getSubject()), page, size);
    }

    @PostMapping("/mine")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CUSTOMER')")
    public AppointmentConfirmationResponse requestCustomerAppointment(
        @Valid @RequestBody GuestAppointmentRequest request,
        @RequestHeader("Idempotency-Key") String idempotencyKey,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return appointmentService.requestCustomerAppointment(
            request,
            idempotencyKey,
            UUID.fromString(jwt.getSubject())
        );
    }
}
