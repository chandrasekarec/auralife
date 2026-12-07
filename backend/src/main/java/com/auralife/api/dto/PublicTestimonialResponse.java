package com.auralife.api.dto;

import java.time.Instant;
import java.util.UUID;

public record PublicTestimonialResponse(
    UUID id,
    String locale,
    String displayName,
    String content,
    Integer rating,
    Instant publishedAt
) {
}
