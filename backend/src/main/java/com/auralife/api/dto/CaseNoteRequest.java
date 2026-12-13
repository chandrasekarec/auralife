package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CaseNoteRequest(
    @Size(max = 32) String noteType,
    @NotBlank String content
) {}
