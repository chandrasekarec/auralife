package com.auralife.api.dto;

import com.auralife.api.entity.HealingPlanSessionStatus;
import jakarta.validation.constraints.NotNull;

public record HealingPlanStatusRequest(
    @NotNull HealingPlanSessionStatus status
) {
}
