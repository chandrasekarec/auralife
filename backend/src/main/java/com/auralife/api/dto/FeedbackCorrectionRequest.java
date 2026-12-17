package com.auralife.api.dto;

public record FeedbackCorrectionRequest(
    String feedbackType,
    String correction,
    String reason,
    Integer expectedVersion
) {}
