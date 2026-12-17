package com.auralife.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.UUID;

public record RescheduleRequestDecisionRequest(
    @NotNull Decision decision,
    UUID healerId,
    OffsetDateTime scheduledStartAt,
    @Size(max = 1000) String decisionNotes
) {
    public enum Decision {
        APPROVED,
        REJECTED
    }
}
