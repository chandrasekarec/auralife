package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CustomerPortalRequestStatus(
    @NotBlank @Pattern(regexp = "OPEN|IN_PROGRESS|RESOLVED|CLOSED|PENDING|APPROVED|REJECTED")
    String status
) {
}
