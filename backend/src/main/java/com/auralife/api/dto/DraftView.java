package com.auralife.api.dto;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record DraftView(
    String formKey,
    UUID entityId,
    Map<String, Object> payload,
    int version,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt
) {
}
