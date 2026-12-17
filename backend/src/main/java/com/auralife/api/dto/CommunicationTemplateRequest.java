package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.List;

public record CommunicationTemplateRequest(
    @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{2,79}$") String code,
    @NotBlank String name,
    @NotBlank @Pattern(regexp = "^(BOOKING_CONFIRMATION|SESSION_REMINDER|RESCHEDULING|CANCELLATION|PAYMENT_ACKNOWLEDGEMENT|HEALING_SESSION_COMPLETION|CUSTOMER_FEEDBACK_REQUEST|HEALING_PROGRESS_FOLLOW_UP|HEALING_PACKAGE_ACTIVATION|NEW_CASE_REGISTRATION|HEALER_ASSIGNMENT|PACKAGE_COMPLETION|MAINTENANCE_SESSION_REMINDER|GENERAL_ANNOUNCEMENT)$") String category,
    @NotBlank @Pattern(regexp = "^(EMAIL|WHATSAPP|SMS|IN_APP)$") String channel,
    @NotBlank @Pattern(regexp = "^(EN|TA|HI)$") String language,
    String subject,
    @NotBlank String body,
    String providerTemplateName,
    List<String> placeholders
) {
}
