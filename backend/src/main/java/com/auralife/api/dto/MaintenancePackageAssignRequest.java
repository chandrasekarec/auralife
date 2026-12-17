package com.auralife.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record MaintenancePackageAssignRequest(
    @NotNull UUID customerId,
    @NotNull UUID caseEpisodeId,
    @NotBlank @Size(max = 160) String packageName,
    @NotBlank @Size(max = 24) String packageType,
    @NotNull @Positive Integer totalSessions,
    @NotNull @DecimalMin("0.01") BigDecimal packagePrice,
    @DecimalMin("0.00") BigDecimal discountAmount,
    LocalDate activationDate,
    LocalDate expiryDate,
    @Size(max = 2000) String specialInstructions,
    boolean overrideEligibility,
    @Size(max = 1000) String eligibilityOverrideReason,
    boolean allowMultiple,
    @Size(max = 1000) String duplicateOverrideReason,
    UUID renewedFromPackageId,
    @Size(max = 1000) String renewalReason
) {}
