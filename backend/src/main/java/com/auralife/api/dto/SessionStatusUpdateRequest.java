package com.auralife.api.dto;

import com.auralife.api.entity.TherapySessionStatus;
import jakarta.validation.constraints.NotNull;

public record SessionStatusUpdateRequest(@NotNull TherapySessionStatus status) {
}
