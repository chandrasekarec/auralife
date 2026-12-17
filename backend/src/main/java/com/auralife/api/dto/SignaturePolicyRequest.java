package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record SignaturePolicyRequest(
    @NotBlank @Pattern(regexp = "CUSTOMER_CONSENT|CUSTOMER_REPORT_ACKNOWLEDGEMENT|HEALER_SIGNATURE|LEAD_PRACTITIONER_APPROVAL|ADMIN_AUTHORIZATION") String documentType,
    @NotBlank @Pattern(regexp = "CUSTOMER|HEALER|LEAD_PRACTITIONER|ADMIN") String requiredSignerRole,
    List<@Pattern(regexp = "DRAWN|TYPED") String> allowedCaptureMethods,
    boolean requireConsent,
    @Positive int expiryHours,
    boolean enabled
) {
}
