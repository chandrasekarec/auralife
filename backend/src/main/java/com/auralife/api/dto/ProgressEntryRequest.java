package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ProgressEntryRequest(
    @NotBlank @Pattern(regexp = "BASELINE|SESSION_UPDATE|OBSERVATION|CUSTOMER_FEEDBACK|FINAL_ASSESSMENT")
    String entryType,
    UUID therapySessionId,
    OffsetDateTime recordedAt,
    @NotBlank @Size(max = 10000) String content,
    @Size(max = 10000) String customerReportedExperience,
    @Size(max = 10000) String symptomChanges,
    @Size(max = 1000) String improvementOrWorsening,
    @Size(max = 10000) String customerFeedback,
    @Size(max = 10000) String practitionerObservations,
    @Size(max = 10000) String followUpRequirements,
    @Size(max = 500) String assessmentMethodology,
    @Size(max = 500) String primaryConcern,
    @Size(max = 10000) String customerReportedSymptoms,
    @Size(max = 10000) String functionalImpact,
    @Size(max = 500) String symptomFrequency,
    @Size(max = 1000) String initialWellbeing,
    List<Map<String, Object>> measurements,
    List<UUID> supportingDocumentIds,
    boolean sharedWithCustomer,
    List<String> customerVisibleMetrics,
    @Size(max = 500) String correctionReason,
    @Min(0) @Max(10) Integer customerSatisfactionScore,
    @Size(max = 10000) String practitionerRemarks
) {}
