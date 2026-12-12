package com.auralife.api.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record DailyAvailabilityResponse(
    UUID healerId,
    LocalDate availableDate,
    int dailyCapacity,
    int remainingCapacity,
    List<String> timeSlots,
    boolean active
) {
}
