package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PricingChangeRequest(
    @NotBlank @Size(max = 1000) String reason
) {
}
