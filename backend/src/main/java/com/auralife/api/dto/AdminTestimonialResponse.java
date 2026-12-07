package com.auralife.api.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminTestimonialResponse(
    UUID id,
    String locale,
    String displayName,
    String content,
    Integer rating,
    boolean approved,
    boolean published,
    Instant submittedAt
) {
}
