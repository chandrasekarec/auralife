package com.auralife.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record FaqUpsertRequest(
    @NotBlank @Pattern(regexp = "^[a-z0-9-]{1,80}$") String pageKey,
    @NotBlank @Pattern(regexp = "en|ta|ta-latn|tanglish|hi") String locale,
    @NotBlank @Size(max = 500) String question,
    @NotBlank @Size(max = 10000) String answer,
    @Min(0) int sortOrder,
    boolean active,
    boolean published
) {
}
