package com.auralife.api.dto;

import com.auralife.api.entity.Program;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record AdminProgramResponse(
    UUID id,
    String slug,
    BigDecimal priceAmount,
    String currency,
    Short sessionCount,
    Short sessionDurationMinutes,
    List<String> sessionTypes,
    boolean active,
    boolean published,
    Map<String, ProgramTranslationView> translations
) {
    public static AdminProgramResponse from(Program program, List<com.auralife.api.entity.ProgramTranslation> translations) {
        Map<String, ProgramTranslationView> mappedTranslations = translations.stream()
            .map(ProgramTranslationView::from)
            .collect(java.util.stream.Collectors.toUnmodifiableMap(
                translation -> translation.locale(),
                translation -> translation
            ));
        return new AdminProgramResponse(
            program.getId(),
            program.getSlug(),
            program.getPriceAmount(),
            program.getCurrency(),
            program.getSessionCount(),
            program.getSessionDurationMinutes(),
            program.getSessionTypes().stream().map(sessionType -> sessionType.name()).sorted().toList(),
            program.isActive(),
            program.isPublished(),
            mappedTranslations
        );
    }
}
