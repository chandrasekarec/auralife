package com.auralife.api.dto;

import java.time.LocalDate;
import java.util.UUID;

public record NotificationMonitoringFilter(
    LocalDate from,
    LocalDate to,
    String channel,
    String status,
    String notificationType,
    String category,
    String search,
    UUID customerId,
    UUID caseEpisodeId,
    UUID sessionId,
    UUID notificationId,
    String providerMessageId,
    String bookingReference,
    String failureCategory,
    String provider,
    String retryStatus,
    String templateName,
    UUID automationRuleId,
    int page,
    int size,
    String sort,
    String direction
) {
}
