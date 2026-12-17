package com.auralife.api.dto;

import java.time.Instant;
import java.util.UUID;

public record PricingAuthorizationResponse(
    UUID leadUserId,
    String leadName,
    String leadEmail,
    UUID authorizedBy,
    String authorizedByName,
    Instant authorizedAt,
    Instant revokedAt,
    UUID revokedBy,
    String revocationReason
) {
}
