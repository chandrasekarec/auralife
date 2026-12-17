package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CustomerPortalFeedbackRequest(
    UUID caseEpisodeId,
    UUID therapySessionId,
    @NotBlank @Pattern(regexp = "EN|TA|HI") String language,
    @NotBlank @Size(max = 4000) String message,
    boolean consentAccepted
) {
}
