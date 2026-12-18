package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class HealerPayoutServiceTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private RecordLifecycleService lifecycle;

    @Test
    void dashboardBindsExactlyOneValuePerPlaceholder() {
        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenReturn(Map.of());
        HealerPayoutService service = new HealerPayoutService(jdbc, lifecycle);

        service.dashboard(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 18),
            null, null, null);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForMap(sql.capture(), parameters.capture());
        assertEquals(sql.getValue().chars().filter(character -> character == '?').count(),
            parameters.getValue().length);
    }
}
