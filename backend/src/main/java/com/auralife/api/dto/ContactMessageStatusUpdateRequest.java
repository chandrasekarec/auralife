package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ContactMessageStatusUpdateRequest(
    @NotBlank @Pattern(regexp = "NEW|IN_REVIEW|CLOSED") String status
) {
}
