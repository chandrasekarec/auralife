package com.auralife.api.dto;

import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import java.util.UUID;

public record HealingPlanScheduleItem(
    @NotNull UUID sessionId,
    @NotNull OffsetDateTime scheduledStartAt
) {
}
