package com.auralife.api.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record CaseAssignmentRequest(
    @NotEmpty List<UUID> healerIds,
    @Size(max = 500) String reason
) {}
