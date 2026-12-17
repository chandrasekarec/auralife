package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record HolidayUpsertRequest(
    @NotBlank @Size(max = 160) String name,
    @NotBlank String type,
    @NotBlank String scope,
    @NotNull LocalDate startDate,
    LocalDate endDate,
    LocalTime startTime,
    LocalTime endTime,
    Integer recurrenceWeekday,
    @Size(max = 2000) String description,
    @Size(max = 2000) String internalRemarks,
    boolean notificationRequired,
    List<UUID> healerIds,
    @Size(max = 500) String changeReason
) {
}
