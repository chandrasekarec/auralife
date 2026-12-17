package com.auralife.api.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminCalendarEvent(
    UUID id,
    String bookingReference,
    String bookingStatus,
    String sessionStatus,
    String bookingType,
    String sessionType,
    String customerName,
    UUID customerId,
    UUID caseId,
    String caseReference,
    String caseName,
    String programName,
    OffsetDateTime requestedStartAt,
    OffsetDateTime scheduledStartAt,
    OffsetDateTime scheduledEndAt,
    Integer durationMinutes,
    UUID healerId,
    String healerName,
    String paymentStatus,
    String packageStatus
) {
}
