package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record TranslationLanguageUpsertRequest(
    @NotBlank @Pattern(regexp = "en|ta|tx|hi") String locale,
    @NotBlank @Size(max = 80) String displayName,
    boolean enabled,
    boolean isDefault
) {
}
