package com.auralife.api.dto;

import com.auralife.api.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record LedgerPaymentRequest(
    @NotNull UUID customerId,
    UUID invoiceId,
    UUID caseEpisodeId,
    UUID healingPlanId,
    @NotNull @Positive BigDecimal amount,
    @NotNull PaymentMethod paymentMethod,
    @Size(min = 3, max = 3) String currency,
    @Size(max = 1000) String remarks
) {}
