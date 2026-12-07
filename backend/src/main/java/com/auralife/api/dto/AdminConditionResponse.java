package com.auralife.api.dto;

import java.util.UUID;

public record AdminConditionResponse(
    UUID id,
    String slug,
    String category,
    String name,
    String description,
    int sortOrder,
    boolean published
) {
}
