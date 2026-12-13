package com.auralife.api.dto;

import java.math.BigDecimal;
import java.util.List;

public record AdminAnalyticsResponse(
    RevenueSummary revenue,
    JourneySummary journey,
    List<HealerWorkload> healerWorkload,
    ClinicalOutcomeSummary clinicalOutcomes
) {
    public record RevenueSummary(
        BigDecimal today,
        BigDecimal thisWeek,
        BigDecimal thisMonth,
        BigDecimal activePackages,
        BigDecimal maintenancePlans,
        BigDecimal pendingBalance
    ) {}

    public record JourneySummary(
        long trialAttendees,
        long activePackageConversions,
        long maintenanceTransitions,
        long newCaseEpisodes
    ) {}

    public record HealerWorkload(
        String healerName,
        long completedSessions,
        long lifetimeSessions
    ) {}

    public record ClinicalOutcomeSummary(
        BigDecimal averageReliefPercent,
        long feedbackCount,
        BigDecimal checkpointTargetPercent
    ) {}
}
