package com.auralife.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ChakraUpsertRequest(
    @NotBlank @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$") String slug,
    @NotBlank @Pattern(regexp = "^#[0-9A-Fa-f]{6}$") String color,
    @Min(1) @Max(11) int sortOrder,
    @NotBlank @Size(max = 120) String name,
    @Size(max = 240) String location,
    @NotBlank @Size(max = 5000) String description,
    boolean active
) {
}
