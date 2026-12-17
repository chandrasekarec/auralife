package com.auralife.api.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CaseStatusUpdateRequest(
    @Pattern(regexp = "DRAFT|PENDING_REVIEW|APPROVED|ACTIVE|ON_HOLD|COMPLETED|CLOSED|REOPENED|CANCELLED|MAINTENANCE|ARCHIVED") String status,
    @Size(max = 500) String reason
) {}
