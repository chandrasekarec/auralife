package com.auralife.api.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CaseAssignmentRequest(
    @NotEmpty List<UUID> healerIds,
    @NotBlank @Size(max = 500) String reason,
    LocalDate startDate,
    LocalDate endDate,
    @Size(max = 2000) String assignmentNotes,
    @Pattern(regexp = "PRIMARY|SUPPORTING") String assignmentType,
    java.util.UUID replacesAssignmentId
) {}
