package com.auralife.api.dto;

import com.auralife.api.entity.NotificationDelivery;
import java.time.Instant;
import java.util.UUID;

public record AdminNotificationDeliveryResponse(
    UUID id,
    UUID appointmentId,
    String bookingReference,
    String channel,
    String eventType,
    String recipient,
    String subject,
    String status,
    String providerMessageId,
    int attempts,
    int maxAttempts,
    Instant nextAttemptAt,
    String lastError,
    Instant sentAt,
    Instant createdAt
) {
    public static AdminNotificationDeliveryResponse from(NotificationDelivery delivery) {
        return new AdminNotificationDeliveryResponse(
            delivery.getId(),
            delivery.getAppointment() == null ? null : delivery.getAppointment().getId(),
            delivery.getAppointment() == null ? null : delivery.getAppointment().getBookingReference(),
            delivery.getChannel(),
            delivery.getEventType(),
            delivery.getRecipient(),
            delivery.getSubject(),
            delivery.getStatus(),
            delivery.getProviderMessageId(),
            delivery.getAttempts(),
            delivery.getMaxAttempts(),
            delivery.getNextAttemptAt(),
            delivery.getLastError(),
            delivery.getSentAt(),
            delivery.getCreatedAt()
        );
    }
}
