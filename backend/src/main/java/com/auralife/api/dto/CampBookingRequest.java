package com.auralife.api.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CampBookingRequest(
    @NotBlank @Size(min = 2, max = 160) String fullName,
    @NotBlank @Size(min = 8, max = 20)
    String phoneE164,
    @Email @Size(max = 254) String email,
    @Size(max = 120) String city,
    @Size(max = 120) String country,
    @NotNull LocalDate campDate,
    @AssertTrue(message = "Privacy consent is required.") boolean privacyConsentAccepted,
    @AssertTrue(message = "Wellness disclaimer consent is required.") boolean wellnessDisclaimerAccepted,
    Boolean emailNotificationsConsentAccepted,
    Boolean whatsappNotificationsConsentAccepted
) {
}
