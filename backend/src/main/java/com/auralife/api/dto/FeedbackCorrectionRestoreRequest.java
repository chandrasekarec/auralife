package com.auralife.api.dto;

public record FeedbackCorrectionRestoreRequest(
    String feedbackType,
    Integer version,
    String reason,
    Integer expectedVersion
) {}
