package com.auralife.api.dto;

import com.auralife.api.entity.HealingPlan;
import com.auralife.api.entity.HealingPlanStatus;
import com.auralife.api.entity.SessionType;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record HealingPlanResponse(
    UUID id,
    UUID customerId,
    String customerName,
    UUID healerId,
    String healerName,
    UUID programId,
    String programSlug,
    int monthlyFrequency,
    SessionType sessionType,
    HealingPlanStatus status,
    LocalDate startsOn,
    LocalDate endsOn,
    OffsetDateTime paymentVerifiedAt,
    Instant createdAt,
    Instant updatedAt
) {
    public static HealingPlanResponse from(HealingPlan plan) {
        return new HealingPlanResponse(
            plan.getId(),
            plan.getCustomer().getId(),
            plan.getCustomer().getFullName(),
            plan.getHealer().getId(),
            plan.getHealer().getDisplayName(),
            plan.getProgram().getId(),
            plan.getProgram().getSlug(),
            plan.getMonthlyFrequency(),
            plan.getSessionType(),
            plan.getStatus(),
            plan.getStartsOn(),
            plan.getEndsOn(),
            plan.getPaymentVerifiedAt(),
            plan.getCreatedAt(),
            plan.getUpdatedAt()
        );
    }
}
