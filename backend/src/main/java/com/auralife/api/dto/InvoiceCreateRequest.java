package com.auralife.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record InvoiceCreateRequest(
    @NotNull UUID customerId,
    UUID sourceAppointmentId,
    UUID caseEpisodeId,
    UUID healingPlanId,
    @NotNull LocalDate invoiceDate,
    LocalDate dueDate,
    @NotBlank @Size(max = 1000) String description,
    @NotEmpty @Valid List<Item> items,
    @PositiveOrZero BigDecimal discountAmount,
    @PositiveOrZero BigDecimal taxAmount
) {
    public record Item(
        @NotBlank @Size(max = 300) String description,
        @NotNull @Positive BigDecimal quantity,
        @NotNull @PositiveOrZero BigDecimal unitPrice,
        @PositiveOrZero BigDecimal discountAmount,
        @PositiveOrZero BigDecimal taxAmount
    ) {}
}
