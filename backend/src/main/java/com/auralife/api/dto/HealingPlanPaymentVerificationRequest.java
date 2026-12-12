package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record HealingPlanPaymentVerificationRequest(
    @NotBlank @Size(max = 160) String transactionReference
) {
}
