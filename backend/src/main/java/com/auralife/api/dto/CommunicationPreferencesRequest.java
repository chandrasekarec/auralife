package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalTime;

public record CommunicationPreferencesRequest(
    @NotBlank @Pattern(regexp = "^(EMAIL|WHATSAPP|SMS|IN_APP)$") String channel,
    @NotNull Boolean enabled,
    @NotBlank @Pattern(regexp = "^(EN|TA|HI)$") String preferredLanguage,
    LocalTime quietHoursStart,
    LocalTime quietHoursEnd
) {
}
