package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.auralife.api.dto.ReportFilters;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.mail.javamail.JavaMailSender;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class ReportCentreServiceTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private AuditTrailService audit;
    @Mock private ReportExportService exports;
    @Mock private JavaMailSender mailSender;

    private ReportCentreService service;

    @BeforeEach
    void setUp() {
        service = new ReportCentreService(jdbc, new ObjectMapper(), audit, exports,
            mailSender, "reports@example.test");
    }

    @Test
    void revenueAnalyticsFiltersAreAppliedBeforeGrouping() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
            .thenReturn(0L);
        when(jdbc.<Map<String, Object>>query(anyString(),
            ArgumentMatchers.<RowMapper<Map<String, Object>>>any(), any(Object[].class)))
            .thenReturn(List.of());

        service.preview("ADMIN", null, "REVENUE_ANALYTICS",
            new ReportFilters(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31),
                null, null, null, null, null, null, null, null, null, null), 0, 20);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(sql.capture(), eq(Long.class), parameters.capture());

        int filtersStart = sql.getValue().indexOf("WHERE 1=1");
        int groupByStart = sql.getValue().indexOf("GROUP BY date_trunc('month',p.paid_at)");
        assertTrue(filtersStart >= 0);
        assertTrue(groupByStart > filtersStart);
        assertTrue(sql.getValue().substring(filtersStart, groupByStart)
            .contains("p.status='PAID' AND p.paid_at IS NOT NULL"));
        assertTrue(sql.getValue().substring(filtersStart, groupByStart)
            .contains("p.paid_at >= ? AND p.paid_at < ?"));
        assertEquals(2, parameters.getValue().length);
    }
}
