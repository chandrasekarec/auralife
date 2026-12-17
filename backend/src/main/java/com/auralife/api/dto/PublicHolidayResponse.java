package com.auralife.api.dto;

import java.time.LocalDate;
import java.time.LocalTime;

public record PublicHolidayResponse(
    String name,
    String type,
    LocalDate startDate,
    LocalDate endDate,
    LocalTime startTime,
    LocalTime endTime,
    Integer recurrenceWeekday,
    String description
) {
}
