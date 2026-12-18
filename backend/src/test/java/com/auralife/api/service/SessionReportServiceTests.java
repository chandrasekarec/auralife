package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.auralife.api.exception.ApiException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class SessionReportServiceTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private ApprovalWorkflowService approvals;
    @Mock private RecordLifecycleService lifecycle;
    @Mock private ReportExportService exports;

    private SessionReportService service;

    @BeforeEach
    void setUp() {
        service = new SessionReportService(jdbc, approvals, lifecycle, exports);
    }

    @Test
    void healerReportListIsScopedToTheAuthenticatedHealer() {
        UUID actorId = UUID.randomUUID();
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        service.listForRole(null, null, null, null, null, null, null, null, null,
            "HEALER", actorId);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForList(sql.capture(), parameters.capture());
        assertTrue(sql.getValue().contains("h.user_id=?"));
        assertTrue(sql.getValue().contains("cah.case_episode_id=a.case_episode_id"));
        assertTrue(sql.getValue().contains(
            "cah.status IN ('ACTIVE','ON_HOLD','REASSIGNMENT_REQUESTED'))))"));
        assertEquals("HEALER", parameters.getValue()[21]);
        assertEquals(actorId, parameters.getValue()[23]);
        assertEquals(sql.getValue().chars().filter(character -> character == '?').count(),
            parameters.getValue().length);
    }

    @Test
    void reportDetailBindsOnlyTheSqlParameters() {
        when(jdbc.queryForList(anyString(), any(Object[].class)))
            .thenReturn(List.of(new LinkedHashMap<>()));

        service.detailForRole(UUID.randomUUID(), "ADMIN", null);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForList(sql.capture(), parameters.capture());
        assertTrue(sql.getValue().contains(
            "cah.status IN ('ACTIVE','ON_HOLD','REASSIGNMENT_REQUESTED'))))"));
        assertEquals(sql.getValue().chars().filter(character -> character == '?').count(),
            parameters.getValue().length);
    }

    @Test
    void unknownReportRoleIsRejectedBeforeReadingAnySessionData() {
        ApiException error = assertThrows(ApiException.class, () -> service.listForRole(
            null, null, null, null, null, null, null, null, null, "CUSTOMER", UUID.randomUUID()));

        assertEquals("SESSION_REPORT_ROLE_REQUIRED", error.getCode());
        verifyNoInteractions(jdbc);
    }
}
