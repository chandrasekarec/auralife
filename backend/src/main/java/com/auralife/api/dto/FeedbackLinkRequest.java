package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record FeedbackLinkRequest(
    @NotBlank @Size(max = 8) String language,
    UUID caseEpisodeId,
    UUID therapySessionId
) {}
