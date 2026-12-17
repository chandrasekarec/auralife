package com.auralife.api.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CustomerSessionCreateRequest(
    @NotNull UUID appointmentId
) {
}
