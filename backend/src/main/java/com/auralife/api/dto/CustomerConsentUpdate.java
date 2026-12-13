package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CustomerConsentUpdate(
    @Pattern(regexp = "SERVICE|PROMOTIONAL") String consentPurpose,
    @Pattern(regexp = "PRIVACY_POLICY|TERMS|WHATSAPP|SMS|EMAIL") String channel,
    boolean accepted,
    @NotBlank @Size(max = 40) String consentVersion
) {}
