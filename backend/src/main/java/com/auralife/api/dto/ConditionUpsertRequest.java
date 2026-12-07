package com.auralife.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ConditionUpsertRequest(
    @NotBlank @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$") String slug,
    @NotBlank @Pattern(regexp = "body|health|life") String category,
    @NotBlank @Size(max = 180) String name,
    @NotBlank @Size(max = 5000) String description,
    @Min(0) int sortOrder,
    boolean published
) {
}
