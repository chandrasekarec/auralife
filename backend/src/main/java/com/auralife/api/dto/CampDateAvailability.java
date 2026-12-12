package com.auralife.api.dto;

import java.time.LocalDate;

public record CampDateAvailability(
    LocalDate date,
    int remainingCapacity
) {
}
