package com.auralife.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record HealerFollowUpRequest(
    @NotNull UUID caseEpisodeId,
    @NotNull LocalDate followUpDate,
    @Size(max=5000) String customerFeedback,
    @Size(max=6000) String nextSessionRecommendations,
    @Size(max=5000) String notes
) {}
