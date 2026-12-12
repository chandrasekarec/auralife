package com.auralife.api.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AvailableDateResponse(
    UUID healerId,
    LocalDate date,
    int capacity,
    int remainingCapacity,
    List<AvailableSlotResponse> slots
) {
}
