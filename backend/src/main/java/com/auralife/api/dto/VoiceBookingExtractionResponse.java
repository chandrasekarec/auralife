package com.auralife.api.dto;

import java.util.List;

public record VoiceBookingExtractionResponse(
    String fullName,
    String countryCode,
    String phone,
    String email,
    String city,
    String country,
    String programSlug,
    String sessionType,
    String date,
    String time,
    List<String> extractedFields,
    String provider,
    String followUpField
) {
}
