package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record MaintenanceDecisionRequest(
    @Pattern(regexp = "APPROVED|REJECTED|RETURN_FOR_CORRECTION") String decision,
    @NotBlank String reason
) {}
