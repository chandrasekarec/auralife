package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.auralife.api.exception.ApiException;
import java.sql.ResultSet;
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
class PdfVersionHistoryServiceTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private AuditTrailService audit;

    private PdfVersionHistoryService service;

    @BeforeEach
    void setUp() {
        service = new PdfVersionHistoryService(jdbc, new ObjectMapper(), audit);
    }

    @Test
    void restoreRequiresMandatoryReason() {
        ApiException exception = assertThrows(ApiException.class,
            () -> service.restore("ADMIN", UUID.randomUUID(), "CASE_DOCUMENT",
                UUID.randomUUID(), UUID.randomUUID(), " "));

        assertEquals("PDF_RESTORE_REASON_REQUIRED", exception.getCode());
    }

    @Test
    void duplicateLookupReturnsExistingSourceDocument() throws Exception {
        UUID versionGroupId = UUID.randomUUID();
        UUID sourceDocumentId = UUID.randomUUID();
        byte[] pdf = "unchanged".getBytes();
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getObject("source_document_id", UUID.class))
            .thenReturn(sourceDocumentId);
        when(jdbc.<Object>query(anyString(),
            org.mockito.ArgumentMatchers.<RowMapper<Object>>any(),
            eq("CASE_DOCUMENT:" + versionGroupId),
            eq(PdfVersionHistoryService.sha256(pdf))))
            .thenAnswer(invocation -> {
                RowMapper<Object> rowMapper = invocation.getArgument(1);
                return java.util.List.of(rowMapper.mapRow(resultSet, 0));
            });

        assertEquals(sourceDocumentId,
            service.duplicateForCaseDocument(versionGroupId, pdf));
    }

    @Test
    void sha256UsesStableHexEncoding() {
        assertEquals("b94d27b9934d3e08a52e52d7da7dabfac484efe37a5380ee9088f7ace2efcde9",
            PdfVersionHistoryService.sha256("hello world".getBytes()));
    }
}
