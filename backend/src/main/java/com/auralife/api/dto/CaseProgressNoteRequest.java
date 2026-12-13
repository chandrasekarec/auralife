package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CaseProgressNoteRequest(
    @NotBlank @Size(max = 10000) String content,
    @Pattern(regexp = "PROGRESS|OBSERVATION|CUSTOMER_FEEDBACK") String noteType,
    boolean sharedWithCustomer,
    boolean sessionObservation
) {}
