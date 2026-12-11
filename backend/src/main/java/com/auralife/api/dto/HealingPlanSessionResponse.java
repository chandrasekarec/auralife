package com.auralife.api.dto;

import com.auralife.api.entity.HealingPlanSession;
import com.auralife.api.entity.HealingPlanSessionStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record HealingPlanSessionResponse(
    UUID id,
    UUID planId,
    UUID appointmentId,
    LocalDate periodMonth,
    int slotIndex,
    OffsetDateTime scheduledStartAt,
    OffsetDateTime scheduledEndAt,
    HealingPlanSessionStatus status,
    Instant createdAt,
    Instant updatedAt
) {
    public static HealingPlanSessionResponse from(HealingPlanSession session) {
        return new HealingPlanSessionResponse(
            session.getId(),
            session.getPlan().getId(),
            session.getAppointment() == null ? null : session.getAppointment().getId(),
            session.getPeriodMonth(),
            session.getSlotIndex(),
            session.getScheduledStartAt(),
            session.getScheduledEndAt(),
            session.getStatus(),
            session.getCreatedAt(),
            session.getUpdatedAt()
        );
    }
}
