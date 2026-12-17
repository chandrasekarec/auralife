package com.auralife.api.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record RescheduleRequestResponse(
    UUID id,
    UUID appointmentId,
    String bookingReference,
    UUID customerId,
    String customerName,
    UUID caseId,
    String caseReference,
    OffsetDateTime originalAppointmentAt,
    UUID healerId,
    String healerName,
    String sessionFormat,
    String bookingType,
    UUID requestedBy,
    String requestedByRole,
    String reason,
    String remarks,
    String status,
    UUID approvedBy,
    UUID rejectedBy,
    OffsetDateTime requestedAt,
    OffsetDateTime decidedAt,
    String decisionNotes
) {
}
