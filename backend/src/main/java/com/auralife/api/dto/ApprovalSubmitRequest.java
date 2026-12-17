package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;

public record ApprovalSubmitRequest(
    @NotBlank @Size(max = 64) String recordType,
    @NotBlank @Size(max = 64) String action,
    @NotNull UUID recordId,
    UUID customerId,
    UUID caseEpisodeId,
    UUID therapySessionId,
    @Pattern(regexp = "LOW|NORMAL|HIGH|URGENT") String priority,
    Map<String, Object> payload,
    Map<String, Object> originalPayload
) {}
