package com.auralife.api.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

@Service
public class ReportExportService {
    private static final DateTimeFormatter PDF_DATE = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    public ReportFile export(ReportDocument document, String format) {
        String output = format == null ? "CSV" : format.toUpperCase(Locale.ROOT);
        byte[] bytes = switch (output) {
            case "CSV" -> csv(document);
            case "EXCEL" -> excel(document);
            case "PDF" -> pdf(document);
            default -> throw new IllegalArgumentException("Unsupported report format.");
        };
        String extension = switch (output) {
            case "CSV" -> "csv";
            case "EXCEL" -> "xlsx";
            case "PDF" -> "pdf";
            default -> "txt";
        };
        String mediaType = switch (output) {
            case "CSV" -> "text/csv";
            case "EXCEL" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            case "PDF" -> "application/pdf";
            default -> "application/octet-stream";
        };
        String slug = document.title().toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return new ReportFile(bytes, mediaType, "auralife-" + slug + "." + extension);
    }

    private byte[] csv(ReportDocument document) {
        StringBuilder csv = new StringBuilder();
        csv.append('\uFEFF');
        csv.append("AuraLife - ").append(document.title()).append("\r\n");
        csv.append("Generated at,").append(csvCell(document.generatedAt().toString())).append("\r\n");
        csv.append("Applied filters,").append(csvCell(filterText(document.filters()))).append("\r\n");
        csv.append("Summary,").append(csvCell(summaryText(document.summary()))).append("\r\n");
        csv.append("\r\n");
        csv.append(document.columns().stream().filter(column -> column != null).map(column -> column.label())
            .map(this::csvCell).collect(Collectors.joining(","))).append("\r\n");
        for (Map<String, Object> row : document.rows()) {
            csv.append(document.columns().stream()
                .map(column -> csvCell(row.get(column.key())))
                .collect(Collectors.joining(","))).append("\r\n");
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private byte[] excel(ReportDocument document) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            CellStyle titleStyle = workbook.createCellStyle();
            titleStyle.setFillForegroundColor(IndexedColors.DARK_GREEN.getIndex());
            titleStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            titleStyle.setAlignment(HorizontalAlignment.LEFT);
            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 16);
            titleFont.setColor(IndexedColors.WHITE.getIndex());
            titleStyle.setFont(titleFont);

            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFillForegroundColor(IndexedColors.LIGHT_GREEN.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.DARK_GREEN.getIndex());
            headerStyle.setFont(headerFont);

            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.createDataFormat().getFormat("dd-mmm-yyyy"));
            CellStyle dateTimeStyle = workbook.createCellStyle();
            dateTimeStyle.setDataFormat(workbook.createDataFormat().getFormat("dd-mmm-yyyy hh:mm"));
            CellStyle currencyStyle = workbook.createCellStyle();
            currencyStyle.setDataFormat(workbook.createDataFormat().getFormat("\u20B9#,##0.00"));

            Sheet summary = workbook.createSheet("Summary");
            summary.setColumnWidth(0, 6000);
            summary.setColumnWidth(1, 15000);
            Row title = summary.createRow(0);
            title.createCell(0).setCellValue("AuraLife - " + document.title());
            title.getCell(0).setCellStyle(titleStyle);
            summary.addMergedRegion(new CellRangeAddress(0, 0, 0, 1));
            summary.createRow(2).createCell(0).setCellValue("Generated at");
            summary.getRow(2).createCell(1).setCellValue(document.generatedAt().toString());
            summary.createRow(3).createCell(0).setCellValue("Applied filters");
            summary.getRow(3).createCell(1).setCellValue(filterText(document.filters()));
            summary.createRow(4).createCell(0).setCellValue("Summary");
            summary.getRow(4).createCell(1).setCellValue(summaryText(document.summary()));
            summary.createRow(5).createCell(0).setCellValue("Document version");
            summary.getRow(5).createCell(1).setCellValue("AuraLife Reports v1");

            Sheet detail = workbook.createSheet("Detail");
            detail.setColumnWidth(0, 5000);
            Row detailTitle = detail.createRow(0);
            detailTitle.createCell(0).setCellValue(document.title());
            detailTitle.getCell(0).setCellStyle(titleStyle);
            detail.addMergedRegion(new CellRangeAddress(0, 0, 0, Math.max(0, document.columns().size() - 1)));
            detail.createRow(1).createCell(0).setCellValue("Generated at: " + document.generatedAt());
            detail.createRow(2).createCell(0).setCellValue("Filters: " + filterText(document.filters()));
            Row header = detail.createRow(4);
            for (int i = 0; i < document.columns().size(); i++) {
                ReportColumn column = document.columns().get(i);
                header.createCell(i).setCellValue(column.label());
                header.getCell(i).setCellStyle(headerStyle);
                detail.setColumnWidth(i, Math.min(18000, Math.max(3500, column.label().length() * 420)));
            }
            for (int rowIndex = 0; rowIndex < document.rows().size(); rowIndex++) {
                Row row = detail.createRow(rowIndex + 5);
                Map<String, Object> source = document.rows().get(rowIndex);
                for (int columnIndex = 0; columnIndex < document.columns().size(); columnIndex++) {
                    ReportColumn column = document.columns().get(columnIndex);
                    Object value = source.get(column.key());
                    Cell cell = row.createCell(columnIndex);
                    setExcelValue(cell, value, column, dateStyle, dateTimeStyle, currencyStyle);
                }
            }
            if (!document.columns().isEmpty()) {
                detail.setAutoFilter(new CellRangeAddress(4, 4 + document.rows().size(),
                    0, document.columns().size() - 1));
            }
            detail.createFreezePane(0, 5);
            detail.setRepeatingRows(new CellRangeAddress(4, 4, 0, 0));
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not create the Excel report.", ex);
        }
    }

    private byte[] pdf(ReportDocument document) {
        try (PDDocument pdf = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDType0Font font = loadFont(pdf);
            List<PDPage> pages = new ArrayList<>();
            PDPageContentStream stream = null;
            float y = 0;
            try {
                PDPage page = new PDPage(PDRectangle.A4);
                pdf.addPage(page);
                pages.add(page);
                stream = new PDPageContentStream(pdf, page);
                y = drawPageHeader(stream, font, document, true);
                float tableTop = y;
                for (Map<String, Object> row : document.rows()) {
                    if (y < 78) {
                        stream.close();
                        page = new PDPage(PDRectangle.A4);
                        pdf.addPage(page);
                        pages.add(page);
                        stream = new PDPageContentStream(pdf, page);
                        y = drawPageHeader(stream, font, document, false);
                        tableTop = y;
                    }
                    if (y == tableTop) {
                        y = drawTableHeader(stream, font, document.columns(), y);
                    }
                    y = drawTableRow(stream, font, document.columns(), row, y);
                }
                if (document.rows().isEmpty()) {
                    y -= 18;
                    drawText(stream, font, 9, 52, y, "No records matched the applied filters.");
                }
            } finally {
                if (stream != null) stream.close();
            }
            for (int i = 0; i < pages.size(); i++) {
                try (PDPageContentStream footer = new PDPageContentStream(
                    pdf, pages.get(i), PDPageContentStream.AppendMode.APPEND, true, true)) {
                    footer.setStrokingColor(0.82f, 0.86f, 0.84f);
                    footer.moveTo(52, 44);
                    footer.lineTo(543, 44);
                    footer.stroke();
                    drawText(footer, font, 8, 52, 30,
                        "AuraLife Reports v1 · Asia/Kolkata · Page " + (i + 1) + " of " + pages.size());
                }
            }
            pdf.save(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not create the PDF report.", ex);
        }
    }

    private PDType0Font loadFont(PDDocument document) throws IOException {
        try (InputStream fontStream = ReportExportService.class.getResourceAsStream(
            "/fonts/NotoSansTamil-Regular.ttf")) {
            if (fontStream == null) throw new IOException("The Noto Sans Tamil font resource was not found.");
            return PDType0Font.load(document, fontStream);
        }
    }

    private float drawPageHeader(PDPageContentStream stream, PDType0Font font,
        ReportDocument document, boolean firstPage) throws IOException {
        stream.setNonStrokingColor(0.10f, 0.34f, 0.26f);
        stream.addRect(0, 770, 595, 72);
        stream.fill();
        drawText(stream, font, 14, 52, 806, "AURALIFE");
        drawText(stream, font, 8, 420, 806, "REPORTS CENTRE");
        float y = 752;
        drawText(stream, font, 16, 52, y, document.title());
        y -= 22;
        drawText(stream, font, 8, 52, y,
            "Generated " + document.generatedAt().atZoneSameInstant(INDIA).format(PDF_DATE)
                + " · Asia/Kolkata");
        y -= 18;
        if (firstPage) {
            drawText(stream, font, 8, 52, y, "Applied filters: " + filterText(document.filters()));
            y -= 16;
            drawText(stream, font, 8, 52, y, "Summary: " + summaryText(document.summary()));
            y -= 20;
        } else {
            drawText(stream, font, 8, 52, y, "Detailed table - continued");
            y -= 20;
        }
        return y;
    }

    private float drawTableHeader(PDPageContentStream stream, PDType0Font font,
        List<ReportColumn> columns, float y) throws IOException {
        float tableWidth = 491;
        float columnWidth = tableWidth / Math.max(1, columns.size());
        stream.setNonStrokingColor(0.82f, 0.90f, 0.86f);
        stream.addRect(52, y - 18, tableWidth, 18);
        stream.fill();
        float x = 52;
        for (ReportColumn column : columns) {
            drawText(stream, font, 7, x + 2, y - 13,
                truncate(column.label(), font, 7, columnWidth - 4));
            x += columnWidth;
        }
        return y - 22;
    }

    private float drawTableRow(PDPageContentStream stream, PDType0Font font,
        List<ReportColumn> columns, Map<String, Object> row, float y) throws IOException {
        float tableWidth = 491;
        float columnWidth = tableWidth / Math.max(1, columns.size());
        stream.setStrokingColor(0.90f, 0.92f, 0.91f);
        stream.moveTo(52, y - 2);
        stream.lineTo(543, y - 2);
        stream.stroke();
        float x = 52;
        for (ReportColumn column : columns) {
            drawText(stream, font, 7, x + 2, y - 13,
                truncate(formatValue(row.get(column.key())), font, 7, columnWidth - 4));
            x += columnWidth;
        }
        return y - 18;
    }

    private void drawText(PDPageContentStream stream, PDType0Font font, float size,
        float x, float y, String text) throws IOException {
        stream.beginText();
        stream.setFont(font, size);
        stream.setNonStrokingColor(0.10f, 0.18f, 0.15f);
        stream.newLineAtOffset(x, y);
        stream.showText(safeText(text));
        stream.endText();
    }

    private String truncate(String value, PDType0Font font, float size, float width) throws IOException {
        String text = safeText(value);
        if (font.getStringWidth(text) / 1000 * size <= width) return text;
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            String candidate = result + String.valueOf(text.charAt(i));
            if (font.getStringWidth(candidate) / 1000 * size > width - 12) break;
            result.append(text.charAt(i));
        }
        return result + "...";
    }

    private void setExcelValue(Cell cell, Object value, ReportColumn column,
        CellStyle dateStyle, CellStyle dateTimeStyle, CellStyle currencyStyle) {
        if (value == null) return;
        if (value instanceof OffsetDateTime offset) {
            cell.setCellValue(Date.from(offset.toInstant()));
            cell.setCellStyle(column.date() ? dateTimeStyle : dateTimeStyle);
        } else if (value instanceof Instant instant) {
            cell.setCellValue(Date.from(instant));
            cell.setCellStyle(dateTimeStyle);
        } else if (value instanceof LocalDate date) {
            cell.setCellValue(Date.from(date.atStartOfDay(INDIA).toInstant()));
            cell.setCellStyle(dateStyle);
        } else if (value instanceof LocalDateTime dateTime) {
            cell.setCellValue(Date.from(dateTime.atZone(INDIA).toInstant()));
            cell.setCellStyle(dateTimeStyle);
        } else if (value instanceof Date date) {
            cell.setCellValue(date);
            cell.setCellStyle(dateTimeStyle);
        } else if (value instanceof BigDecimal decimal) {
            cell.setCellValue(decimal.doubleValue());
            cell.setCellStyle(column.currency() ? currencyStyle : null);
        } else if (value instanceof Number number) {
            cell.setCellValue(number.doubleValue());
            if (column.currency()) cell.setCellStyle(currencyStyle);
        } else if (value instanceof Boolean bool) {
            cell.setCellValue(bool);
        } else {
            cell.setCellValue(String.valueOf(value));
        }
    }

    private String csvCell(Object value) {
        if (value == null) return "";
        if (value instanceof String text) {
            return csvCell(text);
        }
        return csvCell(formatValue(value), false);
    }

    private String csvCell(String value) {
        return csvCell(value, true);
    }

    private String csvCell(String value, boolean protectFormula) {
        String safe = value == null ? "" : value;
        if (protectFormula && startsWithFormulaCharacter(safe)) {
            safe = "'" + safe;
        }
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\r") || safe.contains("\n")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }

    private boolean startsWithFormulaCharacter(String value) {
        int index = 0;
        while (index < value.length() && Character.isWhitespace(value.charAt(index))) {
            index++;
        }
        return index < value.length()
            && "=+-@".indexOf(value.charAt(index)) >= 0;
    }

    private String formatValue(Object value) {
        if (value == null) return "";
        if (value instanceof OffsetDateTime offset) {
            return offset.atZoneSameInstant(INDIA).format(PDF_DATE);
        }
        if (value instanceof Instant instant) {
            return instant.atZone(INDIA).format(PDF_DATE);
        }
        if (value instanceof LocalDate date) return date.toString();
        if (value instanceof LocalDateTime dateTime) return dateTime.format(PDF_DATE);
        if (value instanceof BigDecimal decimal) return decimal.stripTrailingZeros().toPlainString();
        return String.valueOf(value);
    }

    private String filterText(Map<String, Object> filters) {
        if (filters == null || filters.isEmpty()) return "None";
        return filters.entrySet().stream()
            .map(entry -> entry.getKey() + "=" + entry.getValue())
            .collect(Collectors.joining(", "));
    }

    private String summaryText(Map<String, Object> summary) {
        if (summary == null || summary.isEmpty()) return "No summary values";
        return summary.entrySet().stream()
            .map(entry -> entry.getKey() + "=" + entry.getValue())
            .collect(Collectors.joining(", "));
    }

    private String safeText(String value) {
        return value == null ? "" : value.replaceAll("[\\r\\n\\t]", " ");
    }

    public record ReportColumn(String key, String label, boolean date, boolean currency) {
    }

    public record ReportDocument(
        String title,
        List<ReportColumn> columns,
        List<Map<String, Object>> rows,
        Map<String, Object> filters,
        Map<String, Object> summary,
        OffsetDateTime generatedAt
    ) {
    }

    public record ReportFile(byte[] bytes, String mediaType, String filename) {
    }
}
