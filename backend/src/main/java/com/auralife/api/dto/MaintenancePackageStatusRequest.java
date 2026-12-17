package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MaintenancePackageStatusRequest(
    @NotBlank @Size(max = 24) String status,
    @NotBlank @Size(max = 1000) String reason
) {}
