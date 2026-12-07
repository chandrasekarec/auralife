package com.auralife.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ContactMessageRequest(
    @NotBlank @Size(max = 160) String name,
    @Email @Size(max = 254) String email,
    @NotBlank @Size(min = 10, max = 5000) String message
) {
}
