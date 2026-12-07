package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BookingStatusRequest(
    @NotBlank @Pattern(regexp = "^AL-[A-F0-9]{12}$") String bookingReference,
    @NotBlank @Pattern(regexp = "^\\+[1-9]\\d{7,14}$") String phoneE164
) {
}
