package com.auralife.api.controller;

import com.auralife.api.dto.AdminCalendarBlockRequest;
import com.auralife.api.dto.AdminCalendarResponse;
import com.auralife.api.dto.AppointmentConfirmationResponse;
import com.auralife.api.dto.GuestAppointmentRequest;
import com.auralife.api.service.AppointmentService;
import com.auralife.api.service.AdminCalendarService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@RestController
@RequestMapping("/api/v1/admin/calendar")
public class AdminCalendarController {
    private final AdminCalendarService calendarService;
    private final AppointmentService appointmentService;

    public AdminCalendarController(
        AdminCalendarService calendarService,
        AppointmentService appointmentService
    ) {
        this.calendarService = calendarService;
        this.appointmentService = appointmentService;
    }

    @GetMapping
    public AdminCalendarResponse calendar(
        @RequestParam LocalDate from,
        @RequestParam LocalDate to
    ) {
        return calendarService.calendar(from, to);
    }

    @GetMapping("/slots")
    public List<String> availableSlots(
        @RequestParam UUID appointmentId,
        @RequestParam UUID healerId,
        @RequestParam LocalDate date
    ) {
        return calendarService.availableSlots(appointmentId, healerId, date);
    }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public AppointmentConfirmationResponse createBooking(
        @Valid @RequestBody GuestAppointmentRequest request,
        @RequestHeader("Idempotency-Key") String idempotencyKey,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return appointmentService.requestAdminAppointment(
            request, idempotencyKey, UUID.fromString(jwt.getSubject())
        );
    }

    @PostMapping("/blocks")
    public AdminCalendarResponse.AvailabilityBlock createBlock(
        @Valid @RequestBody AdminCalendarBlockRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return calendarService.createBlock(request, UUID.fromString(jwt.getSubject()));
    }

    @DeleteMapping("/blocks/{blockId}")
    public void deleteBlock(@PathVariable UUID blockId, @AuthenticationPrincipal Jwt jwt) {
        calendarService.deleteBlock(blockId, UUID.fromString(jwt.getSubject()));
    }
}
