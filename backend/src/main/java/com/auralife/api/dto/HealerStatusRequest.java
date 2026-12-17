package com.auralife.api.dto;

import jakarta.validation.constraints.NotNull;

public record HealerStatusRequest(@NotNull Boolean active) {
}
