package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record HealerReassignmentRequest(
    @NotNull UUID healerId,
    @NotBlank @Size(max = 500) String reason
) {}
