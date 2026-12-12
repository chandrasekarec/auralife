package com.auralife.api.dto;

import jakarta.validation.constraints.Size;

public record RefreshRequest(
    @Size(max = 128) String refreshToken
) {
}
