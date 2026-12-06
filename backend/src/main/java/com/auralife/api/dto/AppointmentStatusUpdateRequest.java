package com.auralife.api.dto;

import com.auralife.api.entity.AppointmentStatus;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AppointmentStatusUpdateRequest(
    @NotNull AppointmentStatus status,
    UUID healerId,
    OffsetDateTime scheduledStartAt
) {
}
