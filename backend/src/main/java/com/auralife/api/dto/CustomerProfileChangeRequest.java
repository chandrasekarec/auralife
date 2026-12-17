package com.auralife.api.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.Map;

public record CustomerProfileChangeRequest(
    @NotEmpty Map<String, String> changes,
    @Size(max = 1000) String reason
) {
}
