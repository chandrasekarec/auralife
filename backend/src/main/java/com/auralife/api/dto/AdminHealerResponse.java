package com.auralife.api.dto;

import java.util.List;
import java.util.UUID;

public record AdminHealerResponse(
    UUID id,
    String displayName,
    String timezone,
    String profilePhotoUrl,
    String professionalDesignation,
    List<String> approvedQualifications,
    boolean qualificationsVerified,
    List<String> languagesSupported,
    String sessionFormat,
    boolean active
) {
}
