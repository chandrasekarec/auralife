package com.auralife.api.dto;

import com.auralife.api.entity.SessionType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

public record ProgramUpsertRequest(
    @NotBlank @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$", message = "Use a lowercase, hyphen-separated slug.")
    @Size(max = 100) String slug,
    @PositiveOrZero BigDecimal priceAmount,
    @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be an uppercase three-letter code.")
    String currency,
    @Positive Short sessionCount,
    @Positive Short sessionDurationMinutes,
    @NotEmpty Set<SessionType> sessionTypes,
    boolean active,
    boolean published,
    @NotEmpty Map<String, @Valid ProgramTranslationInput> translations
) {
}
