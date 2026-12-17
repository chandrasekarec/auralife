package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CheckpointReviewDecisionRequest(
    @NotBlank @Pattern(regexp = "APPROVE|RETURN_FOR_CORRECTION") String decision,
    @Size(max = 10000) String comments,
    @Size(max = 1000) String reason
) {}
