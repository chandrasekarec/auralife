package com.auralife.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record HealerManagementRequest(
    @NotBlank @Size(max = 160) String fullName,
    @Size(max = 1000) String profilePhotoUrl,
    LocalDate dateOfBirth,
    @Size(max = 32) String gender,
    @Size(max = 32) String mobileNumber,
    @Size(max = 32) String whatsappNumber,
    @Email @Size(max = 254) String personalEmail,
    @NotBlank @Email @Size(max = 254) String email,
    @Size(max = 64) String preferredLanguage,
    @Size(max = 160) String professionalDisplayName,
    @Size(max = 160) String designation,
    @Size(max = 120) String practitionerType,
    @Size(max = 4000) String qualifications,
    @Size(max = 4000) String certifications,
    @Min(0) @Max(80) int experienceYears,
    @Size(max = 4000) String areasOfPractice,
    @Size(max = 1000) String languagesSupported,
    @Size(max = 8000) String biography,
    @Size(max = 8000) String profileDescription,
    boolean distanceHealing,
    boolean inPersonHealing,
    @Size(max = 200) String supportedSessionTypes,
    @Min(15) @Max(240) int defaultSessionDuration,
    @Min(1) @Max(100) int maxDailySessions,
    @Size(min = 12, max = 72) String initialPassword
) {
}
