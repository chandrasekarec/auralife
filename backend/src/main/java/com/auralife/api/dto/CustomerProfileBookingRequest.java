package com.auralife.api.dto;

import com.auralife.api.entity.SessionType;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record CustomerProfileBookingRequest(
    @NotNull UUID customerId,
    @NotNull UUID caseEpisodeId,
    @NotNull SessionType sessionFormat,
    @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
    @NotNull @Future OffsetDateTime requestedStartAt,
    @NotBlank @Size(max = 64) String timezone,
    @Min(15) @Max(180) int durationMinutes,
    @NotBlank @Size(max = 32) String preferredLanguage,
    @Size(max = 1000) String specialInstructions,
    UUID healerId,
    UUID reservationId,
    @Size(max = 20) List<@Size(max = 255) String> supportingDocumentNames,
    boolean overrideAssignment
) {
}
