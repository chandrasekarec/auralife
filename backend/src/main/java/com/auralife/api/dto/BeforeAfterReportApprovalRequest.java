package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;

public record BeforeAfterReportApprovalRequest(
    @NotBlank String beforeId,
    @NotBlank String afterId
) {}
