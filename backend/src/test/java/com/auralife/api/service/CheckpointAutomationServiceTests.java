package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.auralife.api.dto.CheckpointRuleRequest;
import com.auralife.api.dto.CheckpointSubmissionRequest;
import com.auralife.api.exception.ApiException;

import tools.jackson.databind.ObjectMapper;

class CheckpointAutomationServiceTests {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ObjectMapper mapper = mock(ObjectMapper.class);
    private final AuditTrailService audit = mock(AuditTrailService.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final RecordLifecycleService lifecycle = mock(RecordLifecycleService.class);
    private final CheckpointAutomationService service =
        new CheckpointAutomationService(jdbc,mapper,audit,notifications,lifecycle);

    @Test
    void rejectsSessionMilestoneRuleWithoutMilestone() {
        CheckpointRuleRequest request = new CheckpointRuleRequest(
            "Progress", "PROGRESS_REVIEW", "SESSION_MILESTONE",
            null, List.of(), null, null, java.util.Map.of(),
            false, true, 10);

        ApiException exception = assertThrows(ApiException.class,
            () -> service.upsertRule(null,request,UUID.randomUUID()));

        assertEquals("SESSION_MILESTONE_REQUIRED",exception.getCode());
    }

    @Test
    void rejectsHealerSubmissionForUnassignedCheckpoint() {
        UUID checkpointId = UUID.randomUUID();
        UUID healerUserId = UUID.randomUUID();
        when(jdbc.queryForObject(anyString(),eq(Integer.class),eq(checkpointId),eq(healerUserId)))
            .thenReturn(0);

        ApiException exception = assertThrows(ApiException.class,
            () -> service.submitCheckpoint(checkpointId,healerUserId,
                new CheckpointSubmissionRequest(null,null,null,"COMPLETED",
                    null,null),true));

        assertEquals("CHECKPOINT_NOT_ASSIGNED",exception.getCode());
    }
}
