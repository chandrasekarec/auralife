package com.auralife.api.dto;
import jakarta.validation.constraints.*;
import java.util.UUID;
public record WellnessSubcategoryRequest(
 @NotNull UUID categoryId,
 @NotBlank @Size(max=160) String name,
 @NotBlank @Pattern(regexp="^[a-z0-9]+(?:-[a-z0-9]+)*$") String slug,
 @Size(max=500) String description,
 @Min(0) int displayOrder,
 boolean active
) {}
