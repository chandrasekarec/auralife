package com.auralife.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record PracticeSettingsRequest(
    @NotNull @DecimalMin("0") BigDecimal activeSessionRate,
    @NotNull @DecimalMin("0") BigDecimal maintenanceSessionRate,
    Integer leadDailyCapacity
) {}
