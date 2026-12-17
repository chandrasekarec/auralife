package com.auralife.api.dto;

public record AdminDashboardResponse(
    long customers,
    long pendingAppointments,
    long confirmedAppointments,
    long completedSessions,
    long openContactMessages,
    long totalCases,
    long activeCases,
    long completedCases,
    long totalBookings,
    long upcomingSessions,
    java.math.BigDecimal revenueCollected,
    java.math.BigDecimal pendingPayments
) {
}
