package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BookingStatusRequest(
    @NotBlank @Pattern(regexp = "^AL-[A-F0-9]{12}$") String bookingReference,
    @NotBlank @Size(min = 8, max = 20) String phoneE164
) {
}
