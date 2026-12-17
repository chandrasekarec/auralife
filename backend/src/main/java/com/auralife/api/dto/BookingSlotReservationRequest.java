package com.auralife.api.dto;

import com.auralife.api.entity.SessionType;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import java.util.UUID;

public record BookingSlotReservationRequest(
    @NotNull UUID healerId,
    @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
    @NotNull @Future OffsetDateTime requestedStartAt,
    @Min(15) @Max(180) int durationMinutes,
    @NotNull SessionType sessionFormat
) {
}
