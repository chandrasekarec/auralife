package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;

public record TranslationResourceUpsertRequest(
    @NotBlank @Size(max = 180) String translationKey,
    @NotBlank String englishSource,
    @NotNull Map<String, @NotBlank String> translations,
    @NotBlank @Size(max = 80) String moduleName,
    @Pattern(regexp = "PENDING_TRANSLATION|TRANSLATED|PENDING_VERIFICATION|VERIFIED|REJECTED|NEEDS_CORRECTION")
    String translationStatus,
    @Pattern(regexp = "PENDING_VERIFICATION|VERIFIED|REJECTED|NEEDS_CORRECTION")
    String verificationStatus,
    UUID reviewerId,
    @Size(max = 160) String reviewerName
) {
}
