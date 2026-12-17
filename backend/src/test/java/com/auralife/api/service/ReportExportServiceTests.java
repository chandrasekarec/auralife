package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auralife.api.service.ReportExportService.ReportColumn;
import com.auralife.api.service.ReportExportService.ReportDocument;
import com.auralife.api.service.ReportExportService.ReportFile;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReportExportServiceTests {
    private final ReportExportService service = new ReportExportService();

    @Test
    void csvProtectsSpreadsheetFormulaCharacters() {
        ReportDocument document = document(Map.of(
            "name", "=HYPERLINK(\"https://example.invalid\")",
            "note", "  +SUM(A1:A2)",
            "safe", new BigDecimal("-5")
        ));

        ReportFile file = service.export(document, "CSV");
        String csv = new String(file.bytes(), StandardCharsets.UTF_8);

        assertTrue(csv.contains("'=HYPERLINK"));
        assertTrue(csv.contains("'  +SUM"));
        assertTrue(csv.contains(",-5"));
        assertFalse(csv.contains("\n=HYPERLINK"));
    }

    @Test
    void csvPreservesTamilAndEnglishUnicode() {
        ReportDocument document = document(Map.of(
            "name", "மீனாட்சி Sundar",
            "note", "Healing, wellness"
        ));

        ReportFile file = service.export(document, "CSV");
        String csv = new String(file.bytes(), StandardCharsets.UTF_8);

        assertTrue(csv.contains("மீனாட்சி Sundar"));
        assertTrue(csv.contains("\"Healing, wellness\""));
    }

    private ReportDocument document(Map<String, Object> row) {
        return new ReportDocument(
            "Security Test",
            List.of(
                new ReportColumn("name", "Name", false, false),
                new ReportColumn("note", "Note", false, false),
                new ReportColumn("safe", "Safe", false, false)
            ),
            List.of(row),
            Map.of(),
            Map.of(),
            OffsetDateTime.parse("2026-12-15T10:40:09+05:30")
        );
    }
}
