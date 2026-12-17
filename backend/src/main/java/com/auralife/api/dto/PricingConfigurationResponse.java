package com.auralife.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record PricingConfigurationResponse(
    UUID id,
    String configurationType,
    String code,
    String name,
    String description,
    String sessionType,
    Integer sessionDurationMinutes,
    BigDecimal standardPrice,
    BigDecimal discountedPrice,
    boolean taxApplicable,
    boolean active,
    LocalDate effectiveFrom,
    Integer sessionCount,
    Integer validityDays,
    String discountType,
    BigDecimal discountValue,
    BigDecimal maxDiscountAmount,
    String couponCode,
    OffsetDateTime offerStartAt,
    OffsetDateTime offerEndAt,
    UUID createdBy,
    UUID updatedBy,
    Instant createdAt,
    Instant updatedAt,
    long version
) {
}
