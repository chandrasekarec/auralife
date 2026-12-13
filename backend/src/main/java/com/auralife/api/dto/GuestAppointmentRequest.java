package com.auralife.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.auralife.api.entity.SessionType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.UUID;

public record GuestAppointmentRequest(
    @NotBlank @Size(min = 2, max = 160) String fullName,
    @NotBlank @Size(min = 8, max = 20)
    String phoneE164,
    @Email @Size(max = 254) String email,
    @Size(max = 120) String city,
    @Size(max = 120) String country,
    @NotBlank @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$") String programSlug,
    @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
    @NotNull @Future OffsetDateTime requestedStartAt,
    @NotBlank @Size(max = 64) String timezone,
    @NotNull SessionType sessionType,
    @AssertTrue(message = "Privacy consent is required.") boolean privacyConsentAccepted,
    @AssertTrue(message = "Wellness disclaimer consent is required.") boolean wellnessDisclaimerAccepted,
    Boolean emailNotificationsConsentAccepted,
    Boolean whatsappNotificationsConsentAccepted,
    UUID healerId,
    @Size(max = 500) String healingPurpose,
    @Size(max = 80) String preferredTimeSlot,
    @Size(max = 2048) String clientPhotoUrl,
    UUID wellnessCategoryId,
    UUID wellnessSubcategoryId,
    UUID wellnessProgramId
) {
    public GuestAppointmentRequest(
        String fullName,
        String phoneE164,
        String email,
        String city,
        String country,
        String programSlug,
        OffsetDateTime requestedStartAt,
        String timezone,
        SessionType sessionType,
        boolean privacyConsentAccepted,
        boolean wellnessDisclaimerAccepted,
        Boolean emailNotificationsConsentAccepted,
        Boolean whatsappNotificationsConsentAccepted,
        UUID healerId
    ) {
        this(fullName, phoneE164, email, city, country, programSlug, requestedStartAt,
            timezone, sessionType, privacyConsentAccepted, wellnessDisclaimerAccepted,
            emailNotificationsConsentAccepted, whatsappNotificationsConsentAccepted,
            healerId, null, null, null, null, null, null);
    }
}
