package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record SelfCareCompletionRequest(
    LocalDate activityDate,
    @NotBlank @Size(max = 24) String status,
    UUID occurrenceId,
    @Size(max = 4000) String optionalFeedback
) {}
