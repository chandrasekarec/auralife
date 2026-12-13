package com.auralife.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public record CustomerProfileUpdateRequest(
    @NotBlank @Size(max = 160) String fullName,
    @NotBlank @Size(max = 20) String phoneE164,
    @Email @Size(max = 254) String email,
    @Size(max = 300) String addressLine,
    @Size(max = 120) String city,
    @Size(max = 120) String country,
    @Size(max = 24) String postalCode,
    @Size(max = 160) String preferredName,
    @Past LocalDate dateOfBirth,
    @Size(max = 32) String gender,
    @Size(max = 1000) String profilePhotoUrl,
    @Size(max = 20) String alternateMobileE164,
    @Size(max = 20) String whatsappE164,
    @Pattern(regexp = "WHATSAPP|SMS|EMAIL|PHONE") String preferredContactMethod,
    @Size(max = 120) String state,
    @Size(max = 160) String area,
    @Size(max = 32) String preferredLanguage,
    @Pattern(regexp = "DISTANCE|IN_PERSON") String preferredSessionFormat,
    @Pattern(regexp = "MORNING|AFTERNOON|EVENING") String preferredCommunicationTime,
    @Pattern(regexp = "WHATSAPP|SMS|EMAIL|PHONE") String preferredCommunicationChannel,
    @Size(max = 1000) String communicationInstructions,
    @Size(max = 160) String emergencyContactName,
    @Size(max = 80) String emergencyRelationship,
    @Size(max = 20) String emergencyMobileE164,
    @Size(max = 20) String emergencyAlternateMobileE164,
    @Pattern(regexp = "ACTIVE|INACTIVE") String customerStatus,
    @Pattern(regexp = "PENDING|VERIFIED|UNVERIFIED") String verificationStatus,
    List<CustomerConsentUpdate> consents
) {}
