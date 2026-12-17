package com.auralife.api.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record HealerDailyScheduleResponse(
    UUID appointmentId,
    String bookingReference,
    UUID customerId,
    String customerName,
    String customerPhone,
    String sessionType,
    String preferredTimeSlot,
    String healingPurpose,
    String clientPhotoUrl,
    OffsetDateTime scheduledStartAt,
    OffsetDateTime scheduledEndAt,
    String status,
    String sessionStatus,
    UUID caseEpisodeId,
    String caseName,
    String caseReference,
    String bookingType,
    Integer durationMinutes,
    Integer actualDurationMinutes,
    String specialInstructions
) {}
