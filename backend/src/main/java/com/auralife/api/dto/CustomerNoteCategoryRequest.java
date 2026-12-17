package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CustomerNoteCategoryRequest(
    @NotBlank @Size(max = 80) String name,
    Boolean active
) {}
