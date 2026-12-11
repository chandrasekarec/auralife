package com.auralife.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record HealingPlanScheduleBatchRequest(
    @NotEmpty @Valid List<HealingPlanScheduleItem> sessions
) {
}
