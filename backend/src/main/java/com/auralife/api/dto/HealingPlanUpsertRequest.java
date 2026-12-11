package com.auralife.api.dto;

import com.auralife.api.entity.SessionType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.util.UUID;

public record HealingPlanUpsertRequest(
    @NotNull UUID healerId,
    @NotNull UUID programId,
    @Positive int monthlyFrequency,
    @NotNull SessionType sessionType,
    @NotNull LocalDate startsOn,
    LocalDate endsOn
) {
}
