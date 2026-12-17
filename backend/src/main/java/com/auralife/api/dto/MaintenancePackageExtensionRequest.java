package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record MaintenancePackageExtensionRequest(
    @NotNull LocalDate expiryDate,
    @NotBlank @Size(max = 1000) String reason
) {}
