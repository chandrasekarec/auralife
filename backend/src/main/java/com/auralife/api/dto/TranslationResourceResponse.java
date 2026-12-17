package com.auralife.api.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record TranslationResourceResponse(
    String translationKey,
    String englishSource,
    Map<String, String> translations,
    String moduleName,
    String translationStatus,
    String verificationStatus,
    UUID reviewerId,
    String reviewerName,
    String correctionComment,
    Instant lastUpdatedAt
) {
}
