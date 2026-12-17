package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CustomerNoteUpsertRequest(
    @NotBlank @Size(max = 200) String title,
    @NotBlank @Pattern(regexp = "CUSTOMER|CASE|SESSION") String scope,
    @NotNull UUID categoryId,
    @NotBlank @Size(max = 10000) String content,
    UUID caseEpisodeId,
    UUID therapySessionId,
    UUID relatedBookingId,
    @NotBlank @Pattern(regexp = "INTERNAL|SHARED") String visibility,
    @NotBlank @Pattern(regexp = "NORMAL|IMPORTANT|URGENT") String priority
) {}
