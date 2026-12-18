package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mockingDetails;

import com.auralife.api.exception.ApiException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.invocation.Invocation;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class ClinicalJourneyAnalyticsServiceTests {
    @Mock private JdbcTemplate jdbc;

    @Test
    void clinicalAnalyticsBindsEverySqlParameterAndExcludesPendingProgress() {
        when(jdbc.queryForMap(anyString(),any(Object[].class))).thenReturn(java.util.Map.of());
        when(jdbc.queryForObject(anyString(),eq(Integer.class),any(Object[].class)))
            .thenReturn(0);
        ClinicalJourneyAnalyticsService service=
            new ClinicalJourneyAnalyticsService(jdbc,new ObjectMapper());

        service.clinical(null,null,null,null,null,null,null,null,null,null,null,0,20);

        List<String> sqlStatements=mockingDetails(jdbc).getInvocations().stream()
            .filter(invocation->invocation.getMethod().getName().startsWith("query"))
            .map(ClinicalJourneyAnalyticsServiceTests::sqlFrom)
            .toList();
        assertTrue(sqlStatements.size()>=8);
        assertTrue(sqlStatements.stream().anyMatch(sql->sql.contains("progressPending")));
        assertTrue(sqlStatements.stream().anyMatch(sql->sql.contains("FINAL_ASSESSMENT")));
        String monthlyActivitySql=sqlStatements.stream()
            .filter(sql->sql.contains("generate_series"))
            .findFirst().orElseThrow();
        assertTrue(monthlyActivitySql.contains(
            "LEFT JOIN auralife.appointments a ON a.id=ts.appointment_id"));
        for(Invocation invocation:mockingDetails(jdbc).getInvocations()) {
            if(!invocation.getMethod().getName().startsWith("query")) continue;
            Object[] arguments=invocation.getRawArguments();
            String sql=(String)arguments[0];
            Object[] values=arguments[arguments.length-1] instanceof Object[] array
                ?array:new Object[0];
            assertEquals(sql.chars().filter(character->character=='?').count(),
                values.length,sql);
        }
    }

    @Test
    void healerAnalyticsRejectsUsersWithoutAnActiveHealerProfile() {
        UUID userId=UUID.randomUUID();
        when(jdbc.<Object>query(anyString(),
            org.mockito.ArgumentMatchers.<RowMapper<Object>>any(), eq(userId)))
            .thenReturn(List.<Object>of());
        ClinicalJourneyAnalyticsService service=
            new ClinicalJourneyAnalyticsService(jdbc,new ObjectMapper());

        ApiException exception=assertThrows(ApiException.class,()->service.healerClinical(
            userId,null,null,null,null,null,null,null,null,null,null,0,20));

        assertEquals("HEALER_PROFILE_NOT_FOUND",exception.getCode());
    }

    private static String sqlFrom(Invocation invocation) {
        return (String)invocation.getRawArguments()[0];
    }
}
