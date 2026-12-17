package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.auralife.api.dto.ProgressEntryRequest;
import com.auralife.api.entity.Healer;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.CustomerRepository;
import com.auralife.api.repository.HealerRepository;
import java.sql.ResultSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class ProgressTrackingServiceTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private ApprovalWorkflowService approvals;
    @Mock private AuditTrailService audit;
    @Mock private CustomerRepository customers;
    @Mock private HealerRepository healers;

    private ProgressTrackingService service;

    @BeforeEach
    void setUp() {
        service = new ProgressTrackingService(jdbc, new ObjectMapper(), approvals,
            audit, customers, healers);
    }

    @Test
    void rejectsSessionThatDoesNotBelongToCase() throws Exception {
        UUID caseId = UUID.randomUUID();
        UUID otherCaseId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(caseId)))
            .thenReturn(1);
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getObject("case_episode_id", UUID.class)).thenReturn(otherCaseId);
        when(resultSet.getString("status")).thenReturn("COMPLETED");
        when(jdbc.<Object>query(anyString(),
            org.mockito.ArgumentMatchers.<RowMapper<Object>>any(), eq(sessionId)))
            .thenAnswer(invocation -> {
                RowMapper<Object> rowMapperOne = invocation.getArgument(1);
                return List.of(rowMapperOne.mapRow(resultSet, 0));
            });

        ApiException exception = assertThrows(ApiException.class,
            () -> service.createEntry(caseId, UUID.randomUUID(),
                request("SESSION_UPDATE", sessionId)));

        assertEquals("SESSION_CASE_MISMATCH", exception.getCode());
    }

    @Test
    void doesNotCreateDuplicateProgressForACompletedSession() throws Exception {
        UUID caseId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(caseId)))
            .thenReturn(1);
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getObject("case_episode_id", UUID.class)).thenReturn(caseId);
        when(resultSet.getString("status")).thenReturn("COMPLETED");
        when(jdbc.<Object>query(anyString(),
            org.mockito.ArgumentMatchers.<RowMapper<Object>>any(), eq(sessionId)))
            .thenAnswer(invocation -> {
                RowMapper<Object> rowMapperTwo = invocation.getArgument(1);
                return List.of(rowMapperTwo.mapRow(resultSet, 0));
            });
        when(jdbc.queryForObject(anyString(), eq(Integer.class),
            eq(caseId), eq(sessionId))).thenReturn(1);

        ApiException exception = assertThrows(ApiException.class,
            () -> service.createEntry(caseId, UUID.randomUUID(),
                request("SESSION_UPDATE", sessionId)));

        assertEquals("SESSION_PROGRESS_ALREADY_EXISTS", exception.getCode());
    }

    @Test
    void requiresCorrectionReasonForApprovedEntry() throws Exception {
        UUID caseId = UUID.randomUUID();
        UUID entryId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(caseId)))
            .thenReturn(1);
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("entry_type")).thenReturn("SESSION_UPDATE");
        when(resultSet.getObject("therapy_session_id", UUID.class)).thenReturn(sessionId);
        when(resultSet.getObject("version_group_id", UUID.class))
            .thenReturn(UUID.randomUUID());
        when(resultSet.getInt("version_number")).thenReturn(1);
        when(resultSet.getString("approval_status")).thenReturn("APPROVED");
        when(jdbc.<Object>query(anyString(),
            org.mockito.ArgumentMatchers.<RowMapper<Object>>any(), eq(entryId), eq(caseId)))
            .thenAnswer(invocation -> {
                RowMapper<Object> rowMapperThree = invocation.getArgument(1);
                return List.of(rowMapperThree.mapRow(resultSet, 0));
            });

        ApiException exception = assertThrows(ApiException.class,
            () -> service.editEntry(caseId, entryId, UUID.randomUUID(),
                request("SESSION_UPDATE", sessionId)));

        assertEquals("CORRECTION_REASON_REQUIRED", exception.getCode());
    }

    @Test
    void doesNotAllowSubmittedBaselineChanges() throws Exception {
        UUID caseId = UUID.randomUUID();
        UUID entryId = UUID.randomUUID();
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(caseId)))
            .thenReturn(1);
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("entry_type")).thenReturn("BASELINE");
        when(resultSet.getObject("therapy_session_id", UUID.class)).thenReturn(null);
        when(resultSet.getObject("version_group_id", UUID.class))
            .thenReturn(UUID.randomUUID());
        when(resultSet.getInt("version_number")).thenReturn(1);
        when(resultSet.getString("approval_status")).thenReturn("PENDING_REVIEW");
        when(jdbc.<Object>query(anyString(),
            org.mockito.ArgumentMatchers.<RowMapper<Object>>any(), eq(entryId), eq(caseId)))
            .thenAnswer(invocation -> {
                RowMapper<Object> rowMapperFour = invocation.getArgument(1);
                return List.of(rowMapperFour.mapRow(resultSet, 0));
            });

        ApiException exception = assertThrows(ApiException.class,
            () -> service.editEntry(caseId, entryId, UUID.randomUUID(),
                request("BASELINE", null)));

        assertEquals("BASELINE_IMMUTABLE", exception.getCode());
    }

    @Test
    void healerCannotCreateProgressForAnUnassignedCase() {
        UUID userId = UUID.randomUUID();
        UUID caseId = UUID.randomUUID();
        UUID healerId = UUID.randomUUID();
        Healer healer = mock(Healer.class);
        when(healer.getId()).thenReturn(healerId);
        when(healers.findByUserId(userId)).thenReturn(Optional.of(healer));
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(caseId), eq(healerId)))
            .thenReturn(0);

        ApiException exception = assertThrows(ApiException.class,
            () -> service.createHealerEntry(userId, caseId,
                request("OBSERVATION", null)));

        assertEquals("CASE_NOT_ASSIGNED", exception.getCode());
    }

    @Test
    void calculatesImprovementUsingMetricDirectionAndHandlesZeroBaseline() {
        assertEquals(50.0, ProgressTrackingService.improvementPercent(
            8, 4, "LOWER_IS_BETTER"));
        assertEquals(75.0, ProgressTrackingService.improvementPercent(
            4, 7, "HIGHER_IS_BETTER"));
        assertNull(ProgressTrackingService.improvementPercent(
            0, 7, "HIGHER_IS_BETTER"));
    }

    private ProgressEntryRequest request(String entryType, UUID sessionId) {
        return new ProgressEntryRequest(entryType, sessionId, null, "Recorded progress",
            null, null, null, null, null, null, null, null, null, null,
            null, null, List.of(), List.of(), false, List.of(), null, null, null);
    }
}
