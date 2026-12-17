package com.auralife.api.dto;

import jakarta.validation.constraints.Size;

public record DualReportDecisionRequest(
    @Size(max = 2000) String comment
) {
}
