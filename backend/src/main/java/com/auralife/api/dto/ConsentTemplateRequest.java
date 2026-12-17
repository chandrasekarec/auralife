package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ConsentTemplateRequest(
    @NotBlank @Size(max = 64) String code,
    @NotBlank @Pattern(regexp = "EN|TA|HI") String locale,
    @NotBlank @Size(max = 240) String title,
    @NotBlank @Size(max = 32) String version,
    @NotBlank @Size(max = 2000) String description,
    @NotBlank @Size(max = 30000) String body
) {
}
