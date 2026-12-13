package com.auralife.api.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CaseStatusUpdateRequest(
    @Pattern(regexp = "DRAFT|PENDING_REVIEW|ACTIVE|ON_HOLD|COMPLETED|CANCELLED|MAINTENANCE|ARCHIVED") String status,
    @Size(max = 500) String reason
) {}
