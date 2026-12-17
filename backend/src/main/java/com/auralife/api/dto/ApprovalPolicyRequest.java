package com.auralife.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ApprovalPolicyRequest(
    @Min(1) @Max(10) int requiredLevelCount,
    boolean allRequired,
    @Min(1) @Max(720) int dueHours,
    boolean allowSelfApproval,
    @Size(max = 64) String downstreamAction,
    List<ApprovalPolicyLevelRequest> levels
) {
    public record ApprovalPolicyLevelRequest(
        @Min(1) @Max(10) int levelNumber,
        @NotBlank @Size(max = 32) String requiredRole,
        @Min(1) @Max(20) int requiredCount,
        @Min(1) @Max(20) int minimumApprovals,
        boolean sequential
    ) {}
}
