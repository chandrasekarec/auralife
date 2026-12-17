package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RescheduleRequestCreateRequest(
    @NotBlank @Size(max = 100) String reason,
    @Size(max = 2000) String remarks
) {
}
