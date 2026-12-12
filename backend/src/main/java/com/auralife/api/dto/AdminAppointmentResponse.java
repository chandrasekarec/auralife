package com.auralife.api.dto;

import com.auralife.api.entity.Appointment;
import com.auralife.api.time.IndiaTime;
import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.util.UUID;

public record AdminAppointmentResponse(
    UUID id,
    String bookingReference,
    String status,
    String requestSource,
    String customerName,
    String customerPhone,
    String customerEmail,
    String programSlug,
    String sessionType,
    OffsetDateTime requestedStartAt,
    OffsetDateTime scheduledStartAt,
    OffsetDateTime scheduledEndAt,
    String timezone,
    UUID healerId,
    String bookingType,
    LocalDate campDate
) {
    public static AdminAppointmentResponse from(Appointment appointment) {
        return new AdminAppointmentResponse(
            appointment.getId(),
            appointment.getBookingReference(),
            appointment.getStatus().name(),
            appointment.getRequestSource(),
            appointment.getCustomer().getFullName(),
            appointment.getCustomer().getPhoneE164(),
            appointment.getCustomer().getGuestEmail(),
            appointment.getProgram().getSlug(),
            appointment.getSessionType().name(),
            IndiaTime.normalize(appointment.getRequestedStartAt()),
            appointment.getScheduledStartAt() == null ? null : IndiaTime.normalize(appointment.getScheduledStartAt()),
            appointment.getScheduledEndAt() == null ? null : IndiaTime.normalize(appointment.getScheduledEndAt()),
            IndiaTime.ZONE_ID,
            appointment.getHealerId(),
            appointment.getBookingType().name(),
            appointment.getCampDate()
        );
    }
}
