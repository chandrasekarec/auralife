package com.auralife.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record HealingCampSettingsRequest(
    @NotNull boolean enabled,
    @NotNull boolean bookingAvailable,
    @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String startTime,
    @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String endTime,
    @NotBlank @Size(max = 500) String address,
    @NotBlank @Size(max = 1000) String mapsDestinationUrl,
    @NotNull BigDecimal latitude,
    @NotNull BigDecimal longitude,
    @Min(1) @Max(100) int maxParticipants
) {
}
