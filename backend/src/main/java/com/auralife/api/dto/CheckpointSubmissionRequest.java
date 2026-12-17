package com.auralife.api.dto;

import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;

public record CheckpointSubmissionRequest(
    String customerFeedback,
    String healerObservations,
    String progressSummary,
    @Pattern(regexp = "SCHEDULED|PENDING|COMPLETED|OVERDUE|CANCELLED")
    String reviewStatus,
    String nextRecommendedAction,
    LocalDate actualReviewDate
) {}
