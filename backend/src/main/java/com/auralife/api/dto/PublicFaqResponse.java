package com.auralife.api.dto;

import java.util.UUID;

public record PublicFaqResponse(
    UUID id,
    String pageKey,
    String question,
    String answer,
    int sortOrder
) {
}
