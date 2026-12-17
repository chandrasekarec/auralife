package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

public record HealerSessionEntryRequest(
    String conditionBefore,
    String feedbackDuring,
    String techniquesPerformed,
    String areasAddressed,
    String observationsDuring,
    String conditionAfter,
    String healerNotes,
    String nextSessionRecommendations,
    Boolean followUpRequired,
    @Size(max=6) List<Map<String, Object>> progressMeasurements,
    @NotBlank @Pattern(regexp="DRAFT|COMPLETED") String status
) {}
