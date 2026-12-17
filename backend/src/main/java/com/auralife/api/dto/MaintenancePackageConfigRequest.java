package com.auralife.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import java.util.List;

public record MaintenancePackageConfigRequest(
    @NotEmpty @Valid List<PackageType> packageTypes
) {
    public record PackageType(
        @NotBlank @Size(max = 24) String packageType,
        @NotBlank @Size(max = 160) String packageName,
        @NotNull @Positive Integer sequencePosition,
        @NotNull @Positive @Max(18) Integer sessionCount,
        @NotNull @Positive Integer validityDays,
        boolean active
    ) {}
}
