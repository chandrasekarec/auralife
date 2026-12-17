package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record HolidayDecisionRequest(
    @NotBlank String decision,
    @NotBlank @Size(max = 500) String reason
) {
}
