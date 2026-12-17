package com.auralife.api.controller;

import com.auralife.api.dto.AvailableDateResponse;
import com.auralife.api.service.BookingAvailabilityService;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/appointments")
public class PublicAvailabilityController {
    private final BookingAvailabilityService availabilityService;

    public PublicAvailabilityController(BookingAvailabilityService availabilityService) {
        this.availabilityService = availabilityService;
    }

    @GetMapping("/availability")
    public List<AvailableDateResponse> availability(
        @RequestParam LocalDate from,
        @RequestParam LocalDate to,
        @RequestParam(required = false) UUID healerId,
        @RequestParam(defaultValue = "60") int durationMinutes
    ) {
        return availabilityService.publicAvailability(healerId, from, to, durationMinutes);
    }
}
