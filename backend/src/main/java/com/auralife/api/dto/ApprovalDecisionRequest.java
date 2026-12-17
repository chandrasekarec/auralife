package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ApprovalDecisionRequest(
    @NotBlank @Pattern(regexp = "APPROVE|REQUEST_CHANGES|REJECT") String decision,
    @Size(max = 10000) String comments,
    List<@Size(max = 160) String> fields,
    @Size(max = 500) String reason
) {}
