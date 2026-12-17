package com.auralife.api.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record MissedAppointmentDashboardResponse(
    Summary summary,
    List<AttendanceRecord> records,
    Analytics analytics
) {
    public record Summary(
        long totalMissedSessions,
        long customerNoShows,
        long healerNoShows,
        long rescheduleRequests,
        long pendingRescheduling,
        long rescheduledAppointments,
        long cancelledAppointments
    ) {
    }

    public record AttendanceRecord(
        UUID id,
        UUID appointmentId,
        String bookingReference,
        UUID customerId,
        String customerName,
        UUID caseId,
        String caseReference,
        String caseName,
        OffsetDateTime originalAppointmentAt,
        UUID healerId,
        String healerName,
        String sessionFormat,
        String bookingType,
        String bookingStatus,
        String sessionStatus,
        String attendanceStatus,
        String reason,
        String remarks,
        UUID reportedBy,
        OffsetDateTime recordedAt
    ) {
    }

    public record Analytics(
        double customerNoShowRate,
        double healerUnavailabilityRate,
        double reschedulingRate,
        double cancellationRate,
        long freeTrialMissedAppointments,
        List<MissedTrend> missedTrends,
        List<HealerPerformance> healerPerformance
    ) {
    }

    public record MissedTrend(String month, long missedAppointments) {
    }

    public record HealerPerformance(
        UUID healerId,
        String healerName,
        long reconciledAppointments,
        long attendedAppointments,
        long missedAppointments,
        long cancelledAppointments
    ) {
    }
}
