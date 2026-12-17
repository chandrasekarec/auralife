package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.Map;

public record CheckpointRuleRequest(
    @NotBlank String name,
    @Pattern(regexp = "INITIAL_ASSESSMENT|PROGRESS_REVIEW|MIDWAY_REVIEW|FINAL_REVIEW|FOLLOW_UP_REVIEW")
    String checkpointType,
    @Pattern(regexp = "SESSION_MILESTONE|PERCENTAGE|BEFORE_CLOSURE|DAYS_AFTER_COMPLETION")
    String triggerCondition,
    Integer sessionMilestone,
    List<Integer> sessionMilestones,
    Integer completionPercentage,
    Integer dayOffset,
    Map<String, Object> notificationSchedule,
    boolean mandatory,
    boolean active,
    Integer sequenceOrder
) {}
