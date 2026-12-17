package com.auralife.api.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record HolidayResponse(
    UUID id,
    String holidayId,
    String name,
    String type,
    String scope,
    String status,
    LocalDate startDate,
    LocalDate endDate,
    LocalTime startTime,
    LocalTime endTime,
    Integer recurrenceWeekday,
    String description,
    String internalRemarks,
    boolean notificationRequired,
    List<Healer> healers,
    UUID createdById,
    String createdBy,
    OffsetDateTime createdAt,
    UUID updatedById,
    String updatedBy,
    OffsetDateTime updatedAt,
    UUID decidedById,
    String decisionReason,
    List<HolidayConflictResponse> conflicts
) {
    public record Healer(UUID id, String name) {
    }
}
