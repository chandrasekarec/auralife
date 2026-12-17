package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record HealerPasswordResetRequest(
    @NotBlank @Size(min = 12, max = 72) String password
) {
}
