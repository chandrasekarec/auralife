package com.auralife.api.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record AdminCalendarResponse(
    List<AdminCalendarEvent> events,
    CalendarStats stats,
    List<HealerWorkload> healerWorkload,
    List<AvailabilityBlock> blocks,
    List<HealerWorkingHour> weeklyAvailability,
    List<CalendarHoliday> holidays
) {
    public record CalendarStats(
        long todaySessions,
        long upcomingSessions,
        long pendingConfirmations,
        long freeTrialSessions,
        long completedSessions,
        long cancelledOrNoShowSessions
    ) {
    }

    public record HealerWorkload(UUID healerId, String healerName, long sessions) {
    }

    public record AvailabilityBlock(
        UUID id,
        UUID healerId,
        String healerName,
        java.time.OffsetDateTime startsAt,
        java.time.OffsetDateTime endsAt,
        String reason
    ) {
    }

    public record HealerWorkingHour(
        UUID healerId,
        String healerName,
        short weekday,
        LocalTime startTime,
        LocalTime endTime,
        LocalDate effectiveFrom,
        LocalDate effectiveTo
    ) {
    }

    public record CalendarHoliday(
        LocalDate date,
        String reason,
        UUID id,
        String name,
        String type,
        String scope,
        LocalDate endDate,
        LocalTime startTime,
        LocalTime endTime,
        UUID healerId,
        String healerName
    ) {
    }
}
