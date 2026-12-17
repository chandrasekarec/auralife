package com.auralife.api.dto;

import java.util.List;

public record HealerAvailabilityChangeRequest(
    String changeType,
    String date,
    Boolean closeDate,
    Integer dailyCapacity,
    List<String> timeSlots,
    Integer weekday,
    String effectiveFrom,
    Boolean dayOff,
    String startTime,
    String endTime
) {
}
