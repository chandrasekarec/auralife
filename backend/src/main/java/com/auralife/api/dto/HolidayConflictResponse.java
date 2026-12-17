package com.auralife.api.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record HolidayConflictResponse(
    UUID appointmentId,
    String customerName,
    String bookingReference,
    String bookingStatus,
    OffsetDateTime startsAt,
    OffsetDateTime endsAt,
    UUID healerId,
    String healerName
) {
}
