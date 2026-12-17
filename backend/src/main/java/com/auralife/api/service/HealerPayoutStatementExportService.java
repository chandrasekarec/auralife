package com.auralife.api.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import com.auralife.api.exception.ApiException;

@Service
public class HealerPayoutStatementExportService {
    private final HealerPayoutService payouts;

    public HealerPayoutStatementExportService(HealerPayoutService payouts) {
        this.payouts = payouts;
    }

    public StatementFile export(UUID payoutId, UUID ownerUserId, String format) {
        String normalized = format == null ? "PDF" : format.trim().toUpperCase();
        if (!List.of("PDF", "XLSX", "CSV").contains(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "STATEMENT_FORMAT_INVALID",
                "Choose PDF, XLSX or CSV for the payout statement.");
        }
        Map<String, Object> detail = ownerUserId == null
            ? payouts.detail(payoutId) : payouts.ownDetail(payoutId, ownerUserId);
        byte[] bytes = switch (normalized) {
            case "PDF" -> pdf(detail);
            case "XLSX" -> excel(detail);
            default -> csv(detail).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        };
        String extension = normalized.equals("XLSX") ? "xlsx" : normalized.toLowerCase();
        String mediaType = switch (normalized) {
            case "PDF" -> "application/pdf";
            case "XLSX" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            default -> "text/csv";
        };
        return new StatementFile(bytes, "healer-payout-" + detail.get("payoutRef") + "." + extension, mediaType);
    }

    private byte[] pdf(Map<String, Object> detail) {
        List<String> rows = new ArrayList<>();
        rows.add("AuraLife | HEALER PAYOUT STATEMENT");
        rows.add("Healer: " + detail.get("healerName") + " (" + detail.get("healerId") + ")");
        rows.add("Payout ID: " + detail.get("payoutRef"));
        rows.add("Payout period: " + detail.get("periodStart") + " to " + detail.get("periodEnd"));
        rows.add("Status: " + detail.get("status"));
        rows.add("Payment date: " + value(detail.get("paymentDate")));
        rows.add("Payment reference: " + value(detail.get("paymentReference")));
        rows.add("");
        rows.add("SESSION BREAKDOWN");
        rows.add("Date | Customer ref | Type | Rate | Gross");
        for (Map<String, Object> line : maps(detail.get("lines"))) {
            rows.add(line.get("session_date") + " | " + line.get("customer_id") + " | "
                + line.get("session_type") + " | INR " + line.get("rate_amount")
                + " | INR " + line.get("rate_amount"));
        }
        rows.add("");
        rows.add("ADJUSTMENTS / DEDUCTIONS");
        for (Map<String, Object> adjustment : maps(detail.get("adjustmentLines"))) {
            rows.add(adjustment.get("adjustment_type") + " | INR " + adjustment.get("amount")
                + " | " + adjustment.get("reason"));
        }
        rows.add("");
        rows.add("Gross earnings: INR " + detail.get("grossAmount"));
        rows.add("Adjustments: INR " + detail.get("adjustments"));
        rows.add("Deductions: INR " + detail.get("deductions"));
        rows.add("Net payable: INR " + detail.get("netAmount"));
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            float y = 790;
            PDPageContentStream stream = new PDPageContentStream(document, page);
            try {
                for (int i = 0; i < rows.size(); i++) {
                    if (y < 48) {
                        stream.close();
                        page = new PDPage(PDRectangle.A4);
                        document.addPage(page);
                        stream = new PDPageContentStream(document, page);
                        y = 790;
                    }
                    stream.beginText();
                    stream.setFont(new PDType1Font(i == 0
                        ? Standard14Fonts.FontName.HELVETICA_BOLD
                        : Standard14Fonts.FontName.HELVETICA), i == 0 ? 14 : 8);
                    stream.newLineAtOffset(42, y);
                    stream.showText(safe(rows.get(i)));
                    stream.endText();
                    y -= i == 0 ? 26 : 15;
                }
            } finally {
                stream.close();
            }
            document.save(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not create healer payout PDF statement.", exception);
        }
    }

    private byte[] excel(Map<String, Object> detail) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet summary = workbook.createSheet("Payout summary");
            String[][] fields = {
                {"Healer", value(detail.get("healerName"))},
                {"Healer ID", value(detail.get("healerId"))},
                {"Payout ID", value(detail.get("payoutRef"))},
                {"Period", value(detail.get("periodStart")) + " to " + value(detail.get("periodEnd"))},
                {"Status", value(detail.get("status"))},
                {"Payment date", value(detail.get("paymentDate"))},
                {"Payment reference", value(detail.get("paymentReference"))},
                {"Gross earnings", value(detail.get("grossAmount"))},
                {"Adjustments", value(detail.get("adjustments"))},
                {"Deductions", value(detail.get("deductions"))},
                {"Net payable", value(detail.get("netAmount"))}
            };
            for (int i = 0; i < fields.length; i++) {
                Row row = summary.createRow(i);
                row.createCell(0).setCellValue(fields[i][0]);
                row.createCell(1).setCellValue(fields[i][1]);
            }
            Sheet sessions = workbook.createSheet("Session breakdown");
            String[] headers = {"Session date", "Customer reference", "Booking reference",
                "Session type", "Compensation model", "Applicable rate", "Gross earnings"};
            writeHeader(sessions, headers);
            int rowNumber = 1;
            for (Map<String, Object> line : maps(detail.get("lines"))) {
                Row row = sessions.createRow(rowNumber++);
                String[] values = {value(line.get("session_date")), value(line.get("customer_id")),
                    value(line.get("booking_reference")), value(line.get("session_type")),
                    value(line.get("compensation_model")), value(line.get("rate_amount")),
                    value(line.get("rate_amount"))};
                for (int col = 0; col < values.length; col++) row.createCell(col).setCellValue(values[col]);
            }
            Sheet adjustments = workbook.createSheet("Adjustments");
            writeHeader(adjustments, new String[] {"Type", "Amount", "Reason", "Notes",
                "Created by", "Approved by", "Created at", "Approved at"});
            rowNumber = 1;
            for (Map<String, Object> item : maps(detail.get("adjustmentLines"))) {
                Row row = adjustments.createRow(rowNumber++);
                Object[] values = {item.get("adjustment_type"), item.get("amount"), item.get("reason"),
                    item.get("notes"), item.get("created_by_email"), item.get("approved_by_email"),
                    item.get("created_at"), item.get("approved_at")};
                for (int col = 0; col < values.length; col++) row.createCell(col)
                    .setCellValue(value(values[col]));
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not create healer payout Excel statement.", exception);
        }
    }

    private String csv(Map<String, Object> detail) {
        StringBuilder output = new StringBuilder();
        output.append("Healer,Healer ID,Payout ID,Period Start,Period End,Status,Payment Date,Payment Reference,Gross Earnings,Adjustments,Deductions,Net Payable\r\n");
        csvRow(output, detail.get("healerName"), detail.get("healerId"), detail.get("payoutRef"),
            detail.get("periodStart"), detail.get("periodEnd"), detail.get("status"),
            detail.get("paymentDate"), detail.get("paymentReference"), detail.get("grossAmount"),
            detail.get("adjustments"), detail.get("deductions"), detail.get("netAmount"));
        output.append("\r\nSession Date,Customer Reference,Booking Reference,Session Type,Compensation Model,Applicable Rate,Gross Earnings\r\n");
        for (Map<String, Object> line : maps(detail.get("lines"))) {
            csvRow(output, line.get("session_date"), line.get("customer_id"), line.get("booking_reference"),
                line.get("session_type"), line.get("compensation_model"), line.get("rate_amount"), line.get("rate_amount"));
        }
        output.append("\r\nAdjustment Type,Amount,Reason,Notes,Created By,Approved By,Created At,Approved At\r\n");
        for (Map<String, Object> item : maps(detail.get("adjustmentLines"))) {
            csvRow(output, item.get("adjustment_type"), item.get("amount"), item.get("reason"),
                item.get("notes"), item.get("created_by_email"), item.get("approved_by_email"),
                item.get("created_at"), item.get("approved_at"));
        }
        return output.toString();
    }

    private void writeHeader(Sheet sheet, String[] headers) {
        Row row = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) row.createCell(i).setCellValue(headers[i]);
    }

    private List<Map<String, Object>> maps(Object value) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    java.util.LinkedHashMap<String, Object> row = new java.util.LinkedHashMap<>();
                    map.forEach((key, entry) -> row.put(String.valueOf(key), entry));
                    rows.add(row);
                }
            }
        }
        return rows;
    }

    private void csvRow(StringBuilder output, Object... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) output.append(',');
            String cell = value(values[i]);
            if (!(values[i] instanceof Number) && cell.matches("^\\s*[=+@-].*")) {
                cell = "'" + cell;
            }
            output.append('"').append(cell.replace("\"", "\"\"")).append('"');
        }
        output.append("\r\n");
    }

    private String value(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String safe(String value) {
        return value.replaceAll("[^\\x20-\\x7E]", " ");
    }

    private void csvRow(StringBuilder output, Object a, Object b, Object c, Object d, Object e,
        Object f, Object g, Object h, Object i, Object j, Object k, Object l) {
        csvRow(output, new Object[] {a, b, c, d, e, f, g, h, i, j, k, l});
    }

    public record StatementFile(byte[] bytes, String filename, String mediaType) {}
}
