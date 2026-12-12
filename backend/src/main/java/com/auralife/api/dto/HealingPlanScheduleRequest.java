package com.auralife.api.dto;

import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;

public record HealingPlanScheduleRequest(
    @NotNull OffsetDateTime scheduledStartAt
) {
}
