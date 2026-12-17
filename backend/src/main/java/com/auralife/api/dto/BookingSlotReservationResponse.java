package com.auralife.api.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record BookingSlotReservationResponse(
    UUID reservationId,
    UUID healerId,
    OffsetDateTime requestedStartAt,
    OffsetDateTime requestedEndAt,
    OffsetDateTime expiresAt
) {
}
