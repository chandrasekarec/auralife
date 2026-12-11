package com.auralife.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import java.util.List;

public record DailyAvailabilityRequest(
    @Min(1) @Max(100) int dailyCapacity,
    @NotEmpty List<@Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String> timeSlots
) {
}
