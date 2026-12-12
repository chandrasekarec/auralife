package com.auralife.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;

public record MaintenanceTransitionRequest(
    @NotNull @Pattern(regexp = "PLAN_A|PLAN_B|PLAN_C") String plan,
    @NotNull LocalDate startsOn
) {}
