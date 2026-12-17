package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.auralife.api.dto.ApprovalPolicyRequest;
import com.auralife.api.dto.ApprovalDecisionRequest;
import com.auralife.api.dto.ApprovalSubmitRequest;
import com.auralife.api.exception.ApiException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class ApprovalWorkflowServiceTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private AuditTrailService audit;
    @Mock private NotificationService notifications;
    @Mock private RecordLifecycleService lifecycle;
    @Mock private HealerAvailabilityChangeService healerAvailabilityChanges;
    private ApprovalWorkflowService service;

    @BeforeEach
    void setUp() {
        service = new ApprovalWorkflowService(jdbc, new ObjectMapper(), audit, notifications,
            lifecycle, healerAvailabilityChanges);
    }

    @Test
    void rejectsDuplicateActiveSubmission() {
        UUID actor = UUID.randomUUID();
        UUID record = UUID.randomUUID();
        when(jdbc.queryForMap(anyString(), eq("SESSION_REPORT"), eq("SUBMIT_FOR_REVIEW")))
            .thenReturn(Map.of(
                "id", UUID.randomUUID(),
                "required_level_count", 1,
                "due_hours", 48,
                "allow_self_approval", false,
                "downstream_action", "MARK_SESSION_REPORT_APPROVED"));
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(Object[].class)))
            .thenAnswer(invocation -> invocation.getArgument(0).toString().contains("user_roles")
                ? 0 : 1);

        ApprovalSubmitRequest request = new ApprovalSubmitRequest(
            "SESSION_REPORT", "SUBMIT_FOR_REVIEW", record, null, null, null,
            "NORMAL", Map.of("objectives", "Review"), Map.of());

        ApiException error = assertThrows(ApiException.class, () -> service.submit(request, actor));
        assertEquals("ACTIVE_SUBMISSION_EXISTS", error.getCode());
    }

    @Test
    void preventsResubmissionOfActiveSubmission() {
        UUID submissionId = UUID.randomUUID();
        when(jdbc.queryForMap(anyString(), eq(submissionId))).thenReturn(Map.of(
            "id", submissionId,
            "submitted_by", UUID.randomUUID(),
            "status", "UNDER_REVIEW",
            "record_type", "SESSION_REPORT",
            "action", "SUBMIT_FOR_REVIEW",
            "record_id", UUID.randomUUID(),
            "version", 1,
            "original_payload", "{}"));

        ApiException error = assertThrows(ApiException.class,
            () -> service.resubmit(submissionId, UUID.randomUUID(), Map.of()));
        assertEquals("RESUBMISSION_NOT_ALLOWED", error.getCode());
    }

    @Test
    void validatesPolicyLevelCount() {
        ApprovalPolicyRequest request = new ApprovalPolicyRequest(
            2, true, 48, false, null,
            List.of(new ApprovalPolicyRequest.ApprovalPolicyLevelRequest(
                1, "LEAD_PRACTITIONER", 1, 1, true)));

        ApiException error = assertThrows(ApiException.class,
            () -> service.upsertPolicy("SESSION_REPORT", "SUBMIT_FOR_REVIEW", request));
        assertEquals("POLICY_LEVEL_COUNT", error.getCode());
    }

    @Test
    void requiresCommentsWhenChangesAreRequested() {
        UUID actor = UUID.randomUUID();
        UUID submissionId = UUID.randomUUID();
        when(jdbc.queryForMap(anyString(), eq(submissionId))).thenReturn(Map.of(
            "id", submissionId,
            "status", "UNDER_REVIEW",
            "current_level", 1,
            "policy_id", UUID.randomUUID(),
            "required_level_count", 1,
            "allow_self_approval", false,
            "downstream_action", "MARK_SESSION_REPORT_APPROVED"));
        when(jdbc.queryForList(anyString(), eq(submissionId), eq(1), eq(actor)))
            .thenReturn(List.of(Map.of(
                "id", UUID.randomUUID(),
                "reviewer_id", actor,
                "status", "UNDER_REVIEW")));

        ApprovalDecisionRequest request = new ApprovalDecisionRequest(
            "REQUEST_CHANGES", null, List.of("objectives"), null);

        ApiException error = assertThrows(ApiException.class,
            () -> service.decide(submissionId, actor, request));
        assertEquals("CHANGE_REASON_REQUIRED", error.getCode());
    }
}
