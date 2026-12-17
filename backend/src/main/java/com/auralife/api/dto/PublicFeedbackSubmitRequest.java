package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;

public record PublicFeedbackSubmitRequest(
    @NotBlank @Size(max = 8) String language,
    @Size(max = 8000) String writtenFeedback,
    Map<String, String> answers,
    boolean transcriptionConsent,
    boolean voiceConsent
) {}
