package com.auralife.api.dto;

import java.util.UUID;

public record RegistrationResponse(
    UUID userId,
    String status,
    String message
) {
}
