package com.auralife.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record BookingSettingsRequest(
    @Min(1) @Max(31) int monthlyBookingFrequency
) {
}
