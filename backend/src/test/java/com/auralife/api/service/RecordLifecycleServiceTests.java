package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.auralife.api.exception.ApiException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

class RecordLifecycleServiceTests {
    private final RecordLifecycleService service = new RecordLifecycleService(
        mock(JdbcTemplate.class), new ObjectMapper(), mock(AuditTrailService.class));

    @Test
    void doesNotApplyAdministrativeLifecycleToOperationalRecords() {
        ApiException error = assertThrows(ApiException.class, () -> service.submit(
            "APPOINTMENT", UUID.randomUUID(), UUID.randomUUID(), null, null));

        assertEquals("LIFECYCLE_RECORD_TYPE_INVALID", error.getCode());
    }

    @Test
    void requiresAReasonWhenReturningARecordForCorrection() {
        ApiException error = assertThrows(ApiException.class, () -> service.returnForCorrection(
            "SESSION_REPORT", UUID.randomUUID(), UUID.randomUUID(), "  "));

        assertEquals("RETURN_REASON_REQUIRED", error.getCode());
    }

    @Test
    void rejectsReturnReasonsThatCannotBeStoredInTheLifecycleRecord() {
        ApiException error = assertThrows(ApiException.class, () -> service.returnForCorrection(
            "SESSION_REPORT", UUID.randomUUID(), UUID.randomUUID(), "r".repeat(1001)));

        assertEquals("RETURN_REASON_TOO_LONG", error.getCode());
    }
}
