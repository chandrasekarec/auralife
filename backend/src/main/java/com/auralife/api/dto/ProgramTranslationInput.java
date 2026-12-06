package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ProgramTranslationInput(
    @NotBlank @Size(max = 180) String title,
    @NotBlank @Size(max = 10000) String description,
    @Size(max = 5000) String intendedAudience,
    List<@NotBlank @Size(max = 500) String> objectives,
    List<@NotBlank @Size(max = 500) String> sessionProcess
) {
    public ProgramTranslationInput {
        objectives = objectives == null ? List.of() : List.copyOf(objectives);
        sessionProcess = sessionProcess == null ? List.of() : List.copyOf(sessionProcess);
    }
}
