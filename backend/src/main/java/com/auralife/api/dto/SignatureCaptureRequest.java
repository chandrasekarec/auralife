package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record SignatureCaptureRequest(
    @NotBlank @Pattern(regexp = "DRAWN|TYPED") String signatureMode,
    @NotBlank String signatureData,
    boolean consentAccepted,
    @NotBlank @Pattern(regexp = "JWT_SESSION") String authenticationMethod
) {
}
