package com.auralife.api.dto;

import com.auralife.api.entity.Appointment;
import com.auralife.api.time.IndiaTime;
import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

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
    LocalDate campDate,
    UUID customerId,
    UUID caseEpisodeId,
    String caseRef,
    String caseName,
    Short durationMinutes,
    String preferredLanguage,
    String specialInstructions,
    List<String> supportingDocumentNames
) {
    public static AdminAppointmentResponse from(Appointment appointment) {
        return from(appointment, null, null);
    }

    public static AdminAppointmentResponse from(
        Appointment appointment,
        String caseRef,
        String caseName
    ) {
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
            appointment.getCampDate(),
            appointment.getCustomer().getId(),
            appointment.getCaseEpisodeId(),
            caseRef,
            caseName,
            appointment.getDurationMinutes(),
            appointment.getPreferredLanguage(),
            appointment.getSpecialInstructions(),
            supportingDocuments(appointment.getSupportingDocumentNames())
        );
    }

    private static List<String> supportingDocuments(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return JsonMapper.builder().build()
                .readValue(json, new TypeReference<List<String>>() {});
        } catch (RuntimeException exception) {
            return List.of();
        }
    }
}
