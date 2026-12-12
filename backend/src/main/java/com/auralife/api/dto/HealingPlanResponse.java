package com.auralife.api.dto;

import com.auralife.api.entity.HealingPlan;
import com.auralife.api.entity.HealingPlanStatus;
import com.auralife.api.entity.SessionType;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.math.BigDecimal;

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
    UUID caseEpisodeId,
    String lifecycleStage,
    short activeSessionCount,
    String maintenancePlan,
    BigDecimal packageTotal,
    BigDecimal totalPaid,
    BigDecimal outstandingBalance,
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
            plan.getCaseEpisodeId(),
            plan.getLifecycleStage(),
            plan.getActiveSessionCount(),
            plan.getMaintenancePlan(),
            plan.getPackageTotal(),
            plan.getTotalPaid(),
            plan.getOutstandingBalance(),
            plan.getCreatedAt(),
            plan.getUpdatedAt()
        );
    }
}
