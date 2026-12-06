package com.auralife.api.dto;

import java.util.List;
import java.util.UUID;

public record AuthResponse(
    String accessToken,
    String refreshToken,
    String tokenType,
    long expiresInSeconds,
    UUID userId,
    String email,
    List<String> roles
) {
}
