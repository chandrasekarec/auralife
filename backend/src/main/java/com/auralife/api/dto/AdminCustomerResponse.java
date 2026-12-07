package com.auralife.api.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminCustomerResponse(
    UUID id,
    String fullName,
    String phoneE164,
    String email,
    Instant createdAt,
    long appointmentCount
) {
}
