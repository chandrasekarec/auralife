package com.auralife.api.dto;

import com.auralife.api.entity.Appointment;
import com.auralife.api.time.IndiaTime;
import java.time.OffsetDateTime;

public record BookingStatusResponse(
    String bookingReference,
    String status,
    String message,
    String programSlug,
    OffsetDateTime requestedStartAt,
    OffsetDateTime scheduledStartAt
) {
    public static BookingStatusResponse from(Appointment appointment) {
        String message = switch (appointment.getStatus()) {
            case PENDING -> "Your request is pending review. It is not a confirmed appointment.";
            case CONFIRMED, RESCHEDULED -> "Your appointment has been approved and scheduled.";
            case REJECTED -> "Your request was not approved.";
            case CANCELLED -> "Your appointment request was cancelled.";
            case COMPLETED -> "Your appointment is complete.";
            case NO_SHOW -> "The customer did not attend the scheduled appointment.";
        };
        return new BookingStatusResponse(
            appointment.getBookingReference(),
            appointment.getStatus().name(),
            message,
            appointment.getProgram().getSlug(),
            IndiaTime.normalize(appointment.getRequestedStartAt()),
            appointment.getScheduledStartAt() == null ? null : IndiaTime.normalize(appointment.getScheduledStartAt())
        );
    }
}
