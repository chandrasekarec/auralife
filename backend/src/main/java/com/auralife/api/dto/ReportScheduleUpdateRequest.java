package com.auralife.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record ReportScheduleUpdateRequest(
    boolean enabled,
    @NotEmpty List<@Email String> recipientEmails,
    String format,
    ReportFilters filters
) {
}
