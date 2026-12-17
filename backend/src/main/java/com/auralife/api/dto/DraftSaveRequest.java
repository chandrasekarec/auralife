package com.auralife.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;

public record DraftSaveRequest(
    @NotBlank
    @Size(max = 100)
    @Pattern(regexp = "^[a-z0-9][a-z0-9._-]{0,99}$")
    String formKey,
    UUID entityId,
    @Min(0) int version,
    @NotNull Map<String, Object> payload
) {
}
