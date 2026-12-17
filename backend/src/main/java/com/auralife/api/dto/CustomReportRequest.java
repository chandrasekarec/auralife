package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record CustomReportRequest(
    @NotBlank String category,
    @NotEmpty List<@NotBlank String> columns,
    ReportFilters filters,
    String groupBy,
    String sortBy
) {
}
