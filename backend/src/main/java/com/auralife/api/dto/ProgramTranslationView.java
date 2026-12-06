package com.auralife.api.dto;

import com.auralife.api.entity.ProgramTranslation;
import java.util.List;

public record ProgramTranslationView(
    String locale,
    String title,
    String description,
    String intendedAudience,
    List<String> objectives,
    List<String> sessionProcess
) {
    public static ProgramTranslationView from(ProgramTranslation translation) {
        return new ProgramTranslationView(
            translation.getId().getLocale(),
            translation.getTitle(),
            translation.getDescription(),
            translation.getIntendedAudience(),
            translation.getObjectives(),
            translation.getSessionProcess()
        );
    }
}
