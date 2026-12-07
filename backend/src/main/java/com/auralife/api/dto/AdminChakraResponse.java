package com.auralife.api.dto;

import java.util.UUID;

public record AdminChakraResponse(
    UUID id,
    String slug,
    String color,
    int sortOrder,
    String name,
    String location,
    String description,
    boolean active
) {
}
