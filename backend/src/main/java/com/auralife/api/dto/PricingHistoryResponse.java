package com.auralife.api.dto;

import java.time.Instant;
import java.util.UUID;

public record PricingHistoryResponse(
    UUID id,
    UUID configurationId,
    String configurationCode,
    String configurationName,
    String changeType,
    String previousSnapshot,
    String newSnapshot,
    String reason,
    UUID changedBy,
    String changedByName,
    Instant changedAt
) {
}
