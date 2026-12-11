package com.auralife.api.dto;

import java.util.UUID;

public record BookingSettingsResponse(
    UUID healerId,
    int monthlyBookingFrequency
) {
}
