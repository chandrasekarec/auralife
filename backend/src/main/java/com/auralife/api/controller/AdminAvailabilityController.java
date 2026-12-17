package com.auralife.api.controller;

import com.auralife.api.dto.BookingSettingsRequest;
import com.auralife.api.dto.BookingSettingsResponse;
import com.auralife.api.dto.DailyAvailabilityRequest;
import com.auralife.api.dto.DailyAvailabilityResponse;
import com.auralife.api.service.BookingAvailabilityService;
import com.auralife.api.service.AuditTrailService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/healers/{healerId}")
public class AdminAvailabilityController {
    private final BookingAvailabilityService availabilityService;
    private final AuditTrailService audit;

    public AdminAvailabilityController(BookingAvailabilityService availabilityService,
        AuditTrailService audit) {
        this.availabilityService = availabilityService;
        this.audit = audit;
    }

    @GetMapping("/booking-settings")
    public BookingSettingsResponse settings(@PathVariable UUID healerId) {
        return availabilityService.settings(healerId);
    }

    @PutMapping("/booking-settings")
    public BookingSettingsResponse updateSettings(
        @PathVariable UUID healerId,
        @Valid @RequestBody BookingSettingsRequest request
    ) {
        return availabilityService.updateSettings(healerId, request);
    }

    @GetMapping("/availability")
    public List<DailyAvailabilityResponse> availability(
        @PathVariable UUID healerId,
        @RequestParam LocalDate from,
        @RequestParam LocalDate to
    ) {
        return availabilityService.availability(healerId, from, to);
    }

    @PutMapping("/availability/{date}")
    @Transactional
    public DailyAvailabilityResponse upsertAvailability(
        @PathVariable UUID healerId,
        @PathVariable LocalDate date,
        @Valid @RequestBody DailyAvailabilityRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        DailyAvailabilityResponse before = availabilityService.availability(healerId, date, date)
            .stream().findFirst().orElse(null);
        DailyAvailabilityResponse after = availabilityService.upsertAvailability(healerId, date, request);
        audit.record(UUID.fromString(jwt.getSubject()), "HEALER_AVAILABILITY_UPDATED",
            "HEALER_AVAILABILITY", healerId, before == null ? Map.of() : snapshot(before),
            snapshot(after), null, "SUCCESS", null, null, null);
        return after;
    }

    @DeleteMapping("/availability/{date}")
    @Transactional
    public void deleteAvailability(
        @PathVariable UUID healerId,
        @PathVariable LocalDate date,
        @AuthenticationPrincipal Jwt jwt
    ) {
        DailyAvailabilityResponse before = availabilityService.availability(healerId, date, date)
            .stream().findFirst().orElse(null);
        availabilityService.deleteAvailability(healerId, date);
        if (before != null) {
            audit.record(UUID.fromString(jwt.getSubject()), "HEALER_AVAILABILITY_REMOVED",
                "HEALER_AVAILABILITY", healerId, snapshot(before), Map.of("date", date),
                null, "SUCCESS", null, null, null);
        }
    }

    private Map<String, Object> snapshot(DailyAvailabilityResponse availability) {
        return Map.of(
            "date", availability.availableDate(),
            "capacity", availability.dailyCapacity(),
            "remainingCapacity", availability.remainingCapacity(),
            "timeSlots", availability.timeSlots(),
            "active", availability.active()
        );
    }
}
