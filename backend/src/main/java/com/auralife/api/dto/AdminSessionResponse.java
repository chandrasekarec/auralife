package com.auralife.api.dto;

import com.auralife.api.entity.TherapySessionStatus;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminSessionResponse(
    UUID id,
    UUID appointmentId,
    TherapySessionStatus status,
    OffsetDateTime actualStartAt,
    OffsetDateTime actualEndAt,
    Short durationMinutes,
    String customerName,
    String programSlug
) {
}
