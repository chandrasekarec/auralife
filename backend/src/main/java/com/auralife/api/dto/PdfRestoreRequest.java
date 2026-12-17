package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;

public record PdfRestoreRequest(
    @NotBlank(message = "A restoration reason is required.")
    String reason
) {
}
