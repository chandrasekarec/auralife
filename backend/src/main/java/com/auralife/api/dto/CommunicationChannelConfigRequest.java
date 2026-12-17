package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

public record CommunicationChannelConfigRequest(
    @NotNull Boolean enabled,
    @NotBlank String provider,
    Map<String, Object> config
) {
}
