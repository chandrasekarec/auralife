package com.auralife.api.dto;

public record TranslationLanguageResponse(
    String locale,
    String displayName,
    boolean enabled,
    boolean isDefault
) {
}
