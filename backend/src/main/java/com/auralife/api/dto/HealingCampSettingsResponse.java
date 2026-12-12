package com.auralife.api.dto;

import java.math.BigDecimal;
import java.util.List;

public record HealingCampSettingsResponse(
    boolean enabled,
    boolean bookingAvailable,
    String startTime,
    String endTime,
    String timings,
    String address,
    String mapsDestinationUrl,
    BigDecimal latitude,
    BigDecimal longitude,
    int maxParticipants,
    List<CampDateAvailability> upcomingDates
) {
}
