package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record VoiceBookingExtractionRequest(
    @NotBlank @Size(max = 6000) String transcript,
    @NotBlank @Pattern(regexp = "en|ta|tanglish|hi") String locale,
    @Size(max = 10) Map<String, String> currentFields,
    @Pattern(regexp = "fullName|countryCode|phone|email|city|country|programSlug|sessionType|date|time")
    String followUpField
) {
    public VoiceBookingExtractionRequest(String transcript, String locale) {
        this(transcript, locale, Map.of(), null);
    }

    public VoiceBookingExtractionRequest {
        currentFields = currentFields == null
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(currentFields));
    }
}
