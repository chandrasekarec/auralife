package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;

public record ClinicalDocumentationRequest(
    @NotBlank @Pattern(regexp = "DRAFT|PENDING_REVIEW") String status,
    @NotNull Map<String, Object> payload,
    @Size(max = 500) String correctionReason
) {}
