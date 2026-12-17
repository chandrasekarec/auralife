package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record CaseEpisodeCreateRequest(
    UUID customerId,
    @NotBlank @Size(max = 200) String title,
    UUID wellnessCategoryId,
    UUID wellnessSubcategoryId,
    UUID programId,
    @Size(max = 5000) String description,
    @Size(max = 5000) String primaryWellnessConcern,
    @Size(max = 160) String affectedBodyArea,
    LocalDate concernStartedDate,
    @Size(max = 5000) String previousTreatments,
    @Size(max = 5000) String customerGoals,
    @Size(max = 10000) String backgroundInformation,
    @Pattern(regexp = "DISTANCE|IN_PERSON") String preferredSessionFormat,
    @Size(max = 32) String preferredLanguage,
    @Size(max = 160) String preferredDays,
    @Size(max = 160) String preferredTime,
    @Size(max = 5000) String specialInstructions,
    @Size(max = 5000) String additionalNotes,
    LocalDate startDate,
    @Pattern(regexp = "NORMAL|HIGH|URGENT") String priority,
    @Pattern(regexp = "DRAFT|PENDING_REVIEW|ACTIVE|ON_HOLD") String status,
    UUID healerId,
    Boolean consentConfirmed
) {}
