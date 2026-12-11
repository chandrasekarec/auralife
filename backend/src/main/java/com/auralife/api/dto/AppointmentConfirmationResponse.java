package com.auralife.api.dto;

import com.auralife.api.entity.Appointment;
import com.auralife.api.time.IndiaTime;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AppointmentConfirmationResponse(
    UUID appointmentId,
    String bookingReference,
    String status,
    String message,
    String programSlug,
    OffsetDateTime requestedStartAt,
    String bookingType
) {
    public static AppointmentConfirmationResponse from(Appointment appointment) {
        return new AppointmentConfirmationResponse(
            appointment.getId(),
            appointment.getBookingReference(),
            appointment.getStatus().name(),
            "Request received. It is pending and is not a confirmed appointment.",
            appointment.getProgram().getSlug(),
            IndiaTime.normalize(appointment.getRequestedStartAt()),
            appointment.getBookingType().name()
        );
    }
}
