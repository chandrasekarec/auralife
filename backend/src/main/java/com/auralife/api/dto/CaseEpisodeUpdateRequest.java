package com.auralife.api.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record CaseEpisodeUpdateRequest(
    @Size(max = 200) String title,
    UUID wellnessCategoryId,
    UUID wellnessSubcategoryId,
    UUID programId,
    @Size(max = 5000) String description,
    @Size(max = 5000) String primaryWellnessConcern,
    @Size(max = 5000) String customerGoals,
    @Size(max = 10000) String backgroundInformation,
    @Pattern(regexp = "DISTANCE|IN_PERSON") String preferredSessionFormat,
    @Size(max = 32) String preferredLanguage,
    @Size(max = 5000) String specialInstructions,
    @Size(max = 5000) String additionalNotes,
    LocalDate startDate,
    @Pattern(regexp = "NORMAL|HIGH|URGENT") String priority
) {}
