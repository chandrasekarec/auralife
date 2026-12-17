package com.auralife.api.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;
import java.util.Map;

public record CommunicationRuleRequest(
    @NotNull Boolean enabled,
    Integer scheduleOffsetMinutes,
    LocalTime quietHoursStart,
    LocalTime quietHoursEnd,
    @NotNull Boolean consentRequired,
    Map<String, Object> config
) {
}
