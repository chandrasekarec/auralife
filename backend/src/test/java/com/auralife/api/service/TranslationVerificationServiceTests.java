package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.auralife.api.dto.TranslationResourceResponse;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class TranslationVerificationServiceTests {
    @Mock private JdbcTemplate jdbc;

    @Test
    void mapsPostgresTimestampWithTimeZoneToInstant() throws Exception {
        Instant expected = Instant.parse("2026-12-17T10:49:20.016786Z");
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("translation_key")).thenReturn("bookHealing");
        when(resultSet.getString("english_source")).thenReturn("Request an appointment");
        when(resultSet.getString("translations")).thenReturn("{}");
        when(resultSet.getString("module_name")).thenReturn("common");
        when(resultSet.getString("translation_status")).thenReturn("PENDING_TRANSLATION");
        when(resultSet.getString("verification_status")).thenReturn("PENDING_VERIFICATION");
        when(resultSet.getTimestamp("last_updated_at")).thenReturn(Timestamp.from(expected));
        when(jdbc.<TranslationResourceResponse>query(
            anyString(),
            ArgumentMatchers.<RowMapper<TranslationResourceResponse>>any()
        )).thenAnswer(invocation -> {
            RowMapper<TranslationResourceResponse> rowMapper = invocation.getArgument(1);
            return List.of(rowMapper.mapRow(resultSet, 0));
        });

        TranslationVerificationService service =
            new TranslationVerificationService(jdbc, new ObjectMapper());

        List<TranslationResourceResponse> resources = service.list(null, null, null, null);

        assertEquals(expected, resources.get(0).lastUpdatedAt());
    }
}
