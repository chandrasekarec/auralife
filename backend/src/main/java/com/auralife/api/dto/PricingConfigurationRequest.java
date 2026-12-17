package com.auralife.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record PricingConfigurationRequest(
    @NotBlank @Size(max = 24) String configurationType,
    @NotBlank @Size(max = 80) String code,
    @NotBlank @Size(max = 160) String name,
    @Size(max = 1000) String description,
    @Size(max = 20) String sessionType,
    @Min(1) @Max(1440) Integer sessionDurationMinutes,
    @NotNull @DecimalMin("0.00") BigDecimal standardPrice,
    @DecimalMin("0.00") BigDecimal discountedPrice,
    boolean taxApplicable,
    boolean active,
    @NotNull LocalDate effectiveFrom,
    @Min(1) @Max(365) Integer sessionCount,
    @Min(1) @Max(3650) Integer validityDays,
    @Size(max = 24) String discountType,
    @DecimalMin("0.00") BigDecimal discountValue,
    @DecimalMin("0.00") BigDecimal maxDiscountAmount,
    @Size(max = 80) String couponCode,
    OffsetDateTime offerStartAt,
    OffsetDateTime offerEndAt,
    @NotBlank @Size(max = 1000) String reason
) {
}
