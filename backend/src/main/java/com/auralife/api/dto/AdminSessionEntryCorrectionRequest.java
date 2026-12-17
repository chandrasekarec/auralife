package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminSessionEntryCorrectionRequest(
    String conditionBefore,
    String feedbackDuring,
    String techniquesPerformed,
    String areasAddressed,
    String observationsDuring,
    String conditionAfter,
    String healerNotes,
    String nextSessionRecommendations,
    Boolean followUpRequired,
    @NotBlank @Size(max = 1000) String reason
) {}
