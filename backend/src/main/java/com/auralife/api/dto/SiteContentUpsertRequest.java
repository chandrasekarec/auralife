package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;

public record SiteContentUpsertRequest(
    @NotBlank @Pattern(regexp = "^[a-z0-9._-]{1,100}$") String contentKey,
    @NotBlank @Pattern(regexp = "en|ta|ta-latn|tanglish|hi") String locale,
    @Size(max = 100) Map<String, Object> content,
    boolean published
) {
}
