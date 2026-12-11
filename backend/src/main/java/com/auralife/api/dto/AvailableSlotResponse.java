package com.auralife.api.dto;

public record AvailableSlotResponse(
    String time,
    int remainingCapacity
) {
}
