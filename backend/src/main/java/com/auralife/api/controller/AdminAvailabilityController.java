package com.auralife.api.controller;

import com.auralife.api.dto.BookingSettingsRequest;
import com.auralife.api.dto.BookingSettingsResponse;
import com.auralife.api.dto.DailyAvailabilityRequest;
import com.auralife.api.dto.DailyAvailabilityResponse;
import com.auralife.api.service.BookingAvailabilityService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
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

    public AdminAvailabilityController(BookingAvailabilityService availabilityService) {
        this.availabilityService = availabilityService;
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
    public DailyAvailabilityResponse upsertAvailability(
        @PathVariable UUID healerId,
        @PathVariable LocalDate date,
        @Valid @RequestBody DailyAvailabilityRequest request
    ) {
        return availabilityService.upsertAvailability(healerId, date, request);
    }

    @DeleteMapping("/availability/{date}")
    public void deleteAvailability(
        @PathVariable UUID healerId,
        @PathVariable LocalDate date
    ) {
        availabilityService.deleteAvailability(healerId, date);
    }
}
