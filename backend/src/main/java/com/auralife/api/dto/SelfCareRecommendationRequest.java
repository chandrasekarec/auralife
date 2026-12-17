package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record SelfCareRecommendationRequest(
    @NotNull UUID customerId,
    UUID caseEpisodeId,
    UUID therapySessionId,
    UUID healerId,
    @NotBlank @Size(max = 160) String title,
    @Size(max = 4000) String description,
    @NotBlank @Size(max = 8000) String instructions,
    @NotBlank @Size(max = 40) String frequency,
    List<Integer> weekdays,
    LocalTime reminderTime,
    @Size(max = 64) String timezone,
    @NotNull LocalDate startDate,
    LocalDate endDate,
    @NotBlank @Size(max = 8) String language
) {}
