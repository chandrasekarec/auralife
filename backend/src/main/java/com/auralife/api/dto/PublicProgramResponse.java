package com.auralife.api.dto;

import com.auralife.api.entity.Program;
import com.auralife.api.entity.ProgramTranslation;
import java.math.BigDecimal;
import java.util.List;

public record PublicProgramResponse(
    String slug,
    String locale,
    String title,
    String description,
    String intendedAudience,
    List<String> objectives,
    List<String> sessionProcess,
    BigDecimal priceAmount,
    String currency,
    Short sessionCount,
    Short sessionDurationMinutes,
    List<String> sessionTypes
) {
    public static PublicProgramResponse from(Program program, ProgramTranslation translation) {
        return new PublicProgramResponse(
            program.getSlug(),
            translation.getId().getLocale(),
            translation.getTitle(),
            translation.getDescription(),
            translation.getIntendedAudience(),
            translation.getObjectives(),
            translation.getSessionProcess(),
            program.getPriceAmount(),
            program.getCurrency(),
            program.getSessionCount(),
            program.getSessionDurationMinutes(),
            program.getSessionTypes().stream().map(sessionType -> sessionType.name()).sorted().toList()
        );
    }
}
