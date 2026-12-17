package com.auralife.api.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record TestimonialRequest(
    @Pattern(regexp = "en|ta|ta-latn|tanglish|hi") String locale,
    @Size(max = 120) String displayName,
    @NotBlank @Size(min = 10, max = 3000) String content,
    @Min(1) @Max(5) Integer rating,
    @AssertTrue(message = "Consent is required before submitting a testimonial.") boolean consentAccepted
) {
}
