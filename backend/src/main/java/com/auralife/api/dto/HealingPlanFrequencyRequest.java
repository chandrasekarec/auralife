package com.auralife.api.dto;

import jakarta.validation.constraints.Positive;

public record HealingPlanFrequencyRequest(
    @Positive int monthlyFrequency
) {
}
