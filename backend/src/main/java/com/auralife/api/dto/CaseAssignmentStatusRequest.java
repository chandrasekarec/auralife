package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CaseAssignmentStatusRequest(
    @NotBlank
    @Pattern(regexp = "PENDING|ACTIVE|ON_HOLD|REASSIGNMENT_REQUESTED|COMPLETED|CANCELLED")
    String status,
    @NotBlank @Size(max = 500) String reason
) {}
