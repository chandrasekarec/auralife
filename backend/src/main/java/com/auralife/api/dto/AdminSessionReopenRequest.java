package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminSessionReopenRequest(
    @NotBlank @Size(max = 1000) String reason
) {}
