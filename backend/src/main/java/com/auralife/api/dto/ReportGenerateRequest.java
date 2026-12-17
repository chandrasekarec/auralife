package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;

public record ReportGenerateRequest(
    @NotBlank String reportKey,
    @NotBlank String format,
    ReportFilters filters
) {
}
