package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record HealingPlanMonthRequest(
    @NotBlank @Pattern(regexp = "^\\d{4}-\\d{2}$") String yearMonth
) {
}
