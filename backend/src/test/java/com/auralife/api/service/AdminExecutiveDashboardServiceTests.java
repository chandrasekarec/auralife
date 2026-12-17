package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.auralife.api.exception.ApiException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;

class AdminExecutiveDashboardServiceTests {
    @Test
    void rejectsReversedDateRangeBeforeAggregation() {
        JdbcTemplate jdbc=Mockito.mock(JdbcTemplate.class);
        AdminExecutiveDashboardService service=new AdminExecutiveDashboardService(jdbc);

        ApiException exception=assertThrows(ApiException.class,
            () -> service.dashboard(LocalDate.of(2026,12,31),LocalDate.of(2026,12,1)));

        assertEquals("INVALID_DATE_RANGE",exception.getCode());
        Mockito.verifyNoInteractions(jdbc);
    }
}
