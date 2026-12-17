package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;

import com.auralife.api.exception.ApiException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class SessionLimitPolicyTests {
    @Mock
    private JdbcTemplate jdbcTemplate;

    @InjectMocks
    private SessionLimitPolicy policy;

    @Test
    void capsConfiguredEntitlementAtEighteen() {
        UUID caseId = UUID.randomUUID();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(), eq(caseId)))
            .thenReturn(25);

        assertEquals(18, policy.caseEntitlement(caseId));
    }

    @Test
    void rejectsAThSessionWhenTheCaseAlreadyHasEighteen() {
        UUID caseId = UUID.randomUUID();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(caseId)))
            .thenReturn(18);

        assertThrows(ApiException.class, () -> policy.nextSessionNumber(caseId, 18));
    }

    @Test
    void excludesFreeTrialSessionsFromTheRegularSessionLimit() {
        UUID caseId = UUID.randomUUID();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(caseId)))
            .thenReturn(17, 18);

        assertEquals(18, policy.nextSessionNumber(caseId, 18));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, times(2)).queryForObject(sql.capture(), eq(Integer.class), eq(caseId));
        assertEquals(2L, sql.getAllValues().stream()
            .filter(statement -> statement.contains("booking_type <> 'FREE_TRIAL'")).count());
    }
}
