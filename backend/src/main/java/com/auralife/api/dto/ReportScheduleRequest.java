package com.auralife.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record ReportScheduleRequest(
    @NotBlank String reportKey,
    @NotBlank String frequency,
    @NotBlank String format,
    @NotEmpty List<@Email String> recipientEmails,
    ReportFilters filters,
    boolean enabled
) {
}
