package com.auralife.api.dto;

import com.auralife.api.entity.Payment;
import com.auralife.api.entity.PaymentMethod;
import com.auralife.api.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

public record HealingPlanPaymentResponse(
    UUID id,
    UUID planId,
    BigDecimal amount,
    String currency,
    PaymentMethod paymentMethod,
    PaymentStatus status,
    String paymentReference,
    OffsetDateTime paidAt,
    Instant createdAt
) {
    public static HealingPlanPaymentResponse from(Payment payment) {
        return new HealingPlanPaymentResponse(
            payment.getId(),
            payment.getHealingPlan().getId(),
            payment.getAmount(),
            payment.getCurrency(),
            payment.getPaymentMethod(),
            payment.getStatus(),
            payment.getPaymentReference(),
            payment.getPaidAt(),
            payment.getCreatedAt()
        );
    }
}
