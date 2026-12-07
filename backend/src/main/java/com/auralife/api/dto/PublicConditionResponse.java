package com.auralife.api.dto;

public record PublicConditionResponse(
    String slug,
    String category,
    String name,
    String description,
    int sortOrder,
    String programSlug
) {
}
