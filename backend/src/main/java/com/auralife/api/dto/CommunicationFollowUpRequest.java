package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CommunicationFollowUpRequest(
    @NotNull UUID customerId,
    UUID caseEpisodeId,
    UUID sessionId,
    @NotBlank String reason
) {
}
