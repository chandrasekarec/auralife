package com.auralife.api.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminContactMessageResponse(
    UUID id,
    String senderName,
    String senderEmail,
    String message,
    String status,
    Instant createdAt
) {
}
