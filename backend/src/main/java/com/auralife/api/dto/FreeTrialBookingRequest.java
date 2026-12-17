package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.UUID;

public record FreeTrialBookingRequest(
    @NotNull UUID customerId,
    @NotNull UUID caseId,
    @NotNull OffsetDateTime scheduledStartAt,
    @NotBlank String sessionFormat,
    UUID healerId,
    @NotBlank @Size(max = 32) String language,
    @NotBlank @Size(max = 2000) String primaryConcern,
    @Size(max = 4000) String specialInstructions,
    @Size(max = 500) String overrideReason
) { }
