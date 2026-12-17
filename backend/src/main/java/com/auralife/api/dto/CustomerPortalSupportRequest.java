package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CustomerPortalSupportRequest(
    @Pattern(regexp = "GENERAL|BOOKING|PAYMENT|PROFILE|DOCUMENT")
    String category,
    @NotBlank @Size(max = 180) String subject,
    @NotBlank @Size(max = 4000) String message,
    UUID appointmentId
) {
}
