package com.auralife.api.dto;

import java.util.UUID;

public record AdminFaqResponse(
    UUID id,
    String pageKey,
    String locale,
    String question,
    String answer,
    int sortOrder,
    boolean active,
    boolean published
) {
}
