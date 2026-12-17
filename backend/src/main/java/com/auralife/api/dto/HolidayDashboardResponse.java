package com.auralife.api.dto;

public record HolidayDashboardResponse(
    long totalHolidays,
    long upcomingHolidays,
    long practiceHolidays,
    long healerHolidays,
    long pendingHolidayRequests,
    long approvedLeaveRequests
) {
}
