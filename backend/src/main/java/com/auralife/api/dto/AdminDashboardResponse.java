package com.auralife.api.dto;

public record AdminDashboardResponse(
    long customers,
    long pendingAppointments,
    long confirmedAppointments,
    long completedSessions,
    long openContactMessages
) {
}
