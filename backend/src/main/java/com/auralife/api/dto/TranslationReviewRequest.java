package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record TranslationReviewRequest(
    @Pattern(regexp = "en|ta|tx|hi") @NotBlank String locale,
    @NotBlank String translation,
    @Size(max = 2000) String comment,
    @Pattern(regexp = "PENDING_VERIFICATION|VERIFIED|REJECTED|NEEDS_CORRECTION")
    String verificationStatus
) {
}
