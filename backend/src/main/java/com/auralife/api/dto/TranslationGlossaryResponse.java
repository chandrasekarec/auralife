package com.auralife.api.dto;

public record TranslationGlossaryResponse(
    String termKey,
    String englishTerm,
    String tamilTerm,
    String hindiTerm,
    String tanglishTerm
) {
}
