package com.auralife.api.dto;

import com.auralife.api.entity.WellnessProgram;
import java.util.UUID;

public record WellnessProgramResponse(
    UUID id,
    UUID subcategoryId,
    String name,
    String slug,
    String description,
    int displayOrder,
    boolean active
) {
    public static WellnessProgramResponse from(WellnessProgram program) {
        return new WellnessProgramResponse(
            program.getId(),
            program.getSubcategory().getId(),
            program.getName(),
            program.getSlug(),
            program.getDescription(),
            program.getDisplayOrder(),
            program.isActive()
        );
    }
}
