package com.auralife.api.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.auralife.api.exception.ApiException;
import com.auralife.api.time.IndiaTime;

@Service
public class FinancialReportService {
    private static final Set<String> REPORT_TYPES = Set.of(
        "DAILY_FINANCIAL_SUMMARY",
        "MONTHLY_REVENUE_REPORT",
        "ANNUAL_FINANCIAL_REPORT",
        "CUSTOMER_PAYMENT_LEDGER",
        "OUTSTANDING_RECEIVABLES",
        "PACKAGE_REVENUE",
        "REFUND",
        "HEALER_PAYOUT",
        "EXPENSE",
        "PROFIT_LOSS",
        "CASH_FLOW"
    );

    private final JdbcTemplate jdbc;

    public FinancialReportService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public ReportFile export(String reportType, String format, LocalDate from, LocalDate to) {
        String type = reportType == null ? "" : reportType.toUpperCase();
        if (!REPORT_TYPES.contains(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REPORT_TYPE_INVALID",
                "The requested financial report type is invalid.");
        }
        String output = format == null ? "CSV" : format.toUpperCase();
        if (!Set.of("CSV", "EXCEL", "PDF").contains(output)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REPORT_FORMAT_INVALID",
                "Use CSV, EXCEL, or PDF.");
        }
        LocalDate today = LocalDate.now(IndiaTime.ZONE);
        LocalDate start = from == null ? today.withDayOfMonth(1) : from;
        LocalDate end = to == null ? today : to;
        if (end.isBefore(start)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE",
                "The report end date cannot precede the start date.");
        }
        ReportSpec spec = reportSpec(type, start, end);
        byte[] bytes = switch (output) {
            case "CSV" -> csv(spec);
            case "EXCEL" -> excel(spec);
            case "PDF" -> pdf(spec);
            default -> throw new IllegalStateException("Unsupported report format.");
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
        return new ReportFile(
            bytes,
            mediaType,
            "auralife-" + type.toLowerCase().replace('_', '-') + "-" + start + "-to-" + end + "." + extension
        );
    }

    private ReportSpec reportSpec(String type, LocalDate start, LocalDate end) {
        OffsetDateTime startAt = start.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime endAt = end.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        return switch (type) {
            case "DAILY_FINANCIAL_SUMMARY" -> new ReportSpec(
                "Daily Financial Summary",
                List.of("Date", "Revenue", "Refunds", "Expenses", "Net Revenue", "Profit"),
                jdbc.queryForList("""
                    WITH events AS (
                      SELECT (p.paid_at AT TIME ZONE 'Asia/Kolkata')::date AS period,
                        p.amount AS revenue,0::numeric AS refunds,0::numeric AS expenses
                      FROM auralife.payments p
                      WHERE p.status IN ('PAID','REFUNDED') AND p.paid_at >= ? AND p.paid_at < ?
                      UNION ALL
                      SELECT (r.completed_at AT TIME ZONE 'Asia/Kolkata')::date,
                        0::numeric,r.amount,0::numeric
                      FROM auralife.refund_requests r
                      WHERE r.status='COMPLETED' AND r.completed_at >= ? AND r.completed_at < ?
                      UNION ALL
                      SELECT (e.paid_at AT TIME ZONE 'Asia/Kolkata')::date,
                        0::numeric,0::numeric,e.amount
                      FROM auralife.expenses e
                      WHERE e.payment_status='PAID' AND e.paid_at >= ? AND e.paid_at < ?
                    )
                    SELECT period AS date,sum(revenue) AS revenue,sum(refunds) AS refunds,
                      sum(expenses) AS expenses,
                      sum(revenue)-sum(refunds) AS net_revenue,
                      sum(revenue)-sum(refunds)-sum(expenses) AS profit
                    FROM events GROUP BY period ORDER BY period
                    """, startAt, endAt, startAt, endAt, startAt, endAt)
            );
            case "MONTHLY_REVENUE_REPORT" -> new ReportSpec(
                "Monthly Revenue Report",
                List.of("Month", "Revenue", "Refunds", "Net Revenue"),
                jdbc.queryForList("""
                    SELECT date_trunc('month',p.paid_at AT TIME ZONE 'Asia/Kolkata')::date AS month,
                      sum(p.amount) AS revenue,
                      COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                        WHERE r.status='COMPLETED' AND r.completed_at >= ? AND r.completed_at < ?
                          AND date_trunc('month',r.completed_at AT TIME ZONE 'Asia/Kolkata')::date =
                              date_trunc('month',p.paid_at AT TIME ZONE 'Asia/Kolkata')::date),0) AS refunds,
                      sum(p.amount) - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                        WHERE r.status='COMPLETED' AND r.completed_at >= ? AND r.completed_at < ?
                          AND date_trunc('month',r.completed_at AT TIME ZONE 'Asia/Kolkata')::date =
                              date_trunc('month',p.paid_at AT TIME ZONE 'Asia/Kolkata')::date),0) AS net_revenue
                    FROM auralife.payments p
                    WHERE p.status IN ('PAID','REFUNDED') AND p.paid_at >= ? AND p.paid_at < ?
                    GROUP BY month ORDER BY month
                    """, startAt, endAt, startAt, endAt, startAt, endAt)
            );
            case "ANNUAL_FINANCIAL_REPORT" -> new ReportSpec(
                "Annual Financial Report",
                List.of("Year", "Revenue", "Refunds", "Expenses", "Net Profit"),
                jdbc.queryForList("""
                    WITH revenue AS (
                      SELECT date_trunc('year',paid_at AT TIME ZONE 'Asia/Kolkata')::date AS period,
                        sum(amount) AS revenue FROM auralife.payments
                      WHERE status IN ('PAID','REFUNDED') AND paid_at >= ? AND paid_at < ?
                      GROUP BY period
                    ), refunds AS (
                      SELECT date_trunc('year',completed_at AT TIME ZONE 'Asia/Kolkata')::date AS period,
                        sum(amount) AS refunds FROM auralife.refund_requests
                      WHERE status='COMPLETED' AND completed_at >= ? AND completed_at < ?
                      GROUP BY period
                    ), expenses AS (
                      SELECT date_trunc('year',paid_at AT TIME ZONE 'Asia/Kolkata')::date AS period,
                        sum(amount) AS expenses FROM auralife.expenses
                      WHERE payment_status='PAID' AND paid_at >= ? AND paid_at < ?
                      GROUP BY period
                    )
                    SELECT period AS year,COALESCE(revenue,0) AS revenue,COALESCE(refunds,0) AS refunds,
                      COALESCE(expenses,0) AS expenses,
                      COALESCE(revenue,0)-COALESCE(refunds,0)-COALESCE(expenses,0) AS net_profit
                    FROM (
                      SELECT period FROM revenue UNION SELECT period FROM refunds UNION SELECT period FROM expenses
                    ) periods
                    LEFT JOIN revenue USING(period) LEFT JOIN refunds USING(period)
                    LEFT JOIN expenses USING(period) ORDER BY period
                    """, startAt, endAt, startAt, endAt, startAt, endAt)
            );
            case "CUSTOMER_PAYMENT_LEDGER" -> new ReportSpec(
                "Customer Payment Ledger",
                List.of("Customer", "Invoice", "Date", "Type", "Amount", "Status", "Reference"),
                jdbc.queryForList("""
                    SELECT c.full_name AS customer,i.invoice_number,
                      p.paid_at AS date,'PAYMENT' AS type,p.amount,p.status,p.payment_reference AS reference
                    FROM auralife.payments p JOIN auralife.customers c ON c.id=p.customer_id
                      LEFT JOIN auralife.invoices i ON i.id=p.invoice_id
                    WHERE p.status IN ('PAID','REFUNDED') AND p.paid_at >= ? AND p.paid_at < ?
                    UNION ALL
                    SELECT c.full_name,i.invoice_number,r.completed_at,'REFUND',r.amount,r.status,r.refund_reference
                    FROM auralife.refund_requests r JOIN auralife.payments p ON p.id=r.payment_id
                      JOIN auralife.customers c ON c.id=p.customer_id
                      LEFT JOIN auralife.invoices i ON i.id=r.invoice_id
                    WHERE r.status='COMPLETED' AND r.completed_at >= ? AND r.completed_at < ?
                    ORDER BY date DESC
                    """, startAt, endAt, startAt, endAt)
            );
            case "OUTSTANDING_RECEIVABLES" -> new ReportSpec(
                "Outstanding Receivables",
                List.of("Customer", "Invoice", "Invoice Date", "Due Date", "Total", "Paid", "Outstanding", "Status"),
                jdbc.queryForList("""
                    SELECT c.full_name AS customer,i.invoice_number,i.invoice_date,i.due_date,i.total_amount,
                      GREATEST(COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                        WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                        - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                          WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0) AS paid,
                      GREATEST(i.total_amount - COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                        WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                        + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                          WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0) AS outstanding,
                      i.status
                    FROM auralife.invoices i JOIN auralife.customers c ON c.id=i.customer_id
                    WHERE i.invoice_date BETWEEN ? AND ? AND i.status <> 'CANCELLED'
                    ORDER BY i.due_date ASC NULLS LAST
                    """, start, end)
            );
            case "PACKAGE_REVENUE" -> new ReportSpec(
                "Package Revenue",
                List.of("Package", "Customer", "Purchase Amount", "Collected", "Outstanding"),
                jdbc.queryForList("""
                    SELECT COALESCE(pt.title,pr.slug,'Healing package') AS package,c.full_name AS customer,
                      hp.package_total AS purchase_amount,
                      COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                        WHERE p.healing_plan_id=hp.id AND p.status IN ('PAID','REFUNDED')),0)
                        - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                          JOIN auralife.payments p ON p.id=r.payment_id
                          WHERE p.healing_plan_id=hp.id AND r.status='COMPLETED'),0) AS collected,
                      GREATEST(COALESCE(hp.package_total,0)
                        - COALESCE(hp.total_paid,0),0) AS outstanding
                    FROM auralife.healing_plans hp JOIN auralife.customers c ON c.id=hp.customer_id
                      LEFT JOIN auralife.programs pr ON pr.id=hp.program_id
                      LEFT JOIN auralife.program_translations pt ON pt.program_id=pr.id AND pt.locale='en'
                    WHERE hp.created_at >= ? AND hp.created_at < ?
                    ORDER BY collected DESC
                    """, startAt, endAt)
            );
            case "REFUND" -> new ReportSpec(
                "Refund Report",
                List.of("Customer", "Invoice", "Payment Reference", "Amount", "Status", "Requested At", "Completed At", "Reference"),
                jdbc.queryForList("""
                    SELECT c.full_name AS customer,i.invoice_number,p.payment_reference,r.amount,
                      r.status,r.requested_at,r.completed_at,r.refund_reference AS reference
                    FROM auralife.refund_requests r JOIN auralife.payments p ON p.id=r.payment_id
                      JOIN auralife.customers c ON c.id=p.customer_id
                      LEFT JOIN auralife.invoices i ON i.id=r.invoice_id
                    WHERE r.requested_at >= ? AND r.requested_at < ?
                    ORDER BY r.requested_at DESC
                    """, startAt, endAt)
            );
            case "HEALER_PAYOUT" -> new ReportSpec(
                "Healer Payout Report",
                List.of("Healer", "Payout Reference", "Period Start", "Period End", "Gross", "Adjustments", "Deductions", "Net", "Status"),
                jdbc.queryForList("""
                    SELECT h.display_name AS healer,p.payout_ref AS payout_reference,p.period_start,p.period_end,
                      p.gross_amount,p.adjustments,p.deductions,p.net_amount,p.status
                    FROM auralife.healer_payouts p JOIN auralife.healers h ON h.id=p.healer_id
                    WHERE p.period_start <= ? AND p.period_end >= ?
                    ORDER BY h.display_name,p.period_start
                    """, end, start)
            );
            case "EXPENSE" -> new ReportSpec(
                "Expense Report",
                List.of("Date", "Category", "Description", "Amount", "Method", "Payment Status", "Approval Status", "Document"),
                jdbc.queryForList("""
                    SELECT expense_date,category,description,amount,payment_method,payment_status,
                      approval_status,document_reference AS document
                    FROM auralife.expenses
                    WHERE expense_date BETWEEN ? AND ?
                    ORDER BY expense_date DESC
                    """, start, end)
            );
            case "PROFIT_LOSS" -> new ReportSpec(
                "Profit & Loss Summary",
                List.of("Month", "Recognized Revenue", "Approved Expenses", "Net Profit"),
                jdbc.queryForList("""
                    WITH revenue AS (
                      SELECT date_trunc('month',paid_at AT TIME ZONE 'Asia/Kolkata')::date AS period,
                        sum(amount) AS revenue FROM auralife.payments
                      WHERE status IN ('PAID','REFUNDED') AND paid_at >= ? AND paid_at < ?
                      GROUP BY period
                    ), expenses AS (
                      SELECT date_trunc('month',expense_date)::date AS period,
                        sum(amount) AS expenses FROM auralife.expenses
                      WHERE approval_status='APPROVED' AND expense_date BETWEEN ? AND ?
                      GROUP BY period
                    )
                    SELECT period AS month,COALESCE(revenue,0) AS recognized_revenue,
                      COALESCE(expenses,0) AS approved_expenses,
                      COALESCE(revenue,0)-COALESCE(expenses,0) AS net_profit
                    FROM (SELECT period FROM revenue UNION SELECT period FROM expenses) periods
                    LEFT JOIN revenue USING(period) LEFT JOIN expenses USING(period)
                    ORDER BY period
                    """, startAt, endAt, start, end)
            );
            case "CASH_FLOW" -> new ReportSpec(
                "Cash Flow Report",
                List.of("Date", "Cash Inflow", "Refund Outflow", "Expense Outflow", "Net Cash Flow"),
                jdbc.queryForList("""
                    WITH events AS (
                      SELECT (p.paid_at AT TIME ZONE 'Asia/Kolkata')::date AS period,p.amount AS inflow,
                        0::numeric AS refund_outflow,0::numeric AS expense_outflow
                      FROM auralife.payments p
                      WHERE p.status IN ('PAID','REFUNDED') AND p.paid_at >= ? AND p.paid_at < ?
                      UNION ALL
                      SELECT (r.completed_at AT TIME ZONE 'Asia/Kolkata')::date,0::numeric,r.amount,0::numeric
                      FROM auralife.refund_requests r
                      WHERE r.status='COMPLETED' AND r.completed_at >= ? AND r.completed_at < ?
                      UNION ALL
                      SELECT (e.paid_at AT TIME ZONE 'Asia/Kolkata')::date,0::numeric,0::numeric,e.amount
                      FROM auralife.expenses e
                      WHERE e.payment_status='PAID' AND e.paid_at >= ? AND e.paid_at < ?
                    )
                    SELECT period AS date,sum(inflow) AS cash_inflow,sum(refund_outflow) AS refund_outflow,
                      sum(expense_outflow) AS expense_outflow,
                      sum(inflow)-sum(refund_outflow)-sum(expense_outflow) AS net_cash_flow
                    FROM events GROUP BY period ORDER BY period
                    """, startAt, endAt, startAt, endAt, startAt, endAt)
            );
            default -> throw new IllegalStateException("Unsupported report type.");
        };
    }

    private byte[] csv(ReportSpec spec) {
        StringBuilder csv = new StringBuilder();
        csv.append("AuraLife - ").append(spec.title()).append("\r\n");
        csv.append(spec.headers().stream().map(this::csvCell).collect(java.util.stream.Collectors.joining(","))).append("\r\n");
        for (Map<String, Object> row : spec.rows()) {
            csv.append(spec.headers().stream()
                .map(header -> csvCell(value(row, header)))
                .collect(java.util.stream.Collectors.joining(","))).append("\r\n");
        }
        return csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private byte[] excel(ReportSpec spec) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("AuraLife Report");
            var titleStyle = workbook.createCellStyle();
            titleStyle.setFillForegroundColor(IndexedColors.DARK_GREEN.getIndex());
            titleStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            var titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setColor(IndexedColors.WHITE.getIndex());
            titleFont.setFontHeightInPoints((short) 14);
            titleStyle.setFont(titleFont);
            var headerStyle = workbook.createCellStyle();
            headerStyle.setFillForegroundColor(IndexedColors.LIGHT_GREEN.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            var headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            Row title = sheet.createRow(0);
            title.createCell(0).setCellValue(spec.title());
            title.getCell(0).setCellStyle(titleStyle);
            sheet.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(
                0, 0, 0, Math.max(0, spec.headers().size() - 1)));
            Row header = sheet.createRow(1);
            for (int column = 0; column < spec.headers().size(); column++) {
                header.createCell(column).setCellValue(spec.headers().get(column));
                header.getCell(column).setCellStyle(headerStyle);
                sheet.setColumnWidth(column, 4200);
            }
            for (int rowIndex = 0; rowIndex < spec.rows().size(); rowIndex++) {
                Row data = sheet.createRow(rowIndex + 2);
                Map<String, Object> source = spec.rows().get(rowIndex);
                for (int column = 0; column < spec.headers().size(); column++) {
                    data.createCell(column).setCellValue(value(source, spec.headers().get(column)));
                }
            }
            sheet.createFreezePane(0, 2);
            sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(
                1, spec.rows().size() + 1, 0, spec.headers().size() - 1));
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not create the Excel financial report.", ex);
        }
    }

    private byte[] pdf(ReportSpec spec) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()));
            document.addPage(page);
            PDPageContentStream stream = new PDPageContentStream(document, page);
            PDType1Font titleFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font normalFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            float y = page.getMediaBox().getHeight() - 42;
            stream.beginText();
            stream.setFont(titleFont, 16);
            stream.newLineAtOffset(40, y);
            stream.showText("AuraLife - " + spec.title());
            stream.endText();
            y -= 34;
            stream.beginText();
            stream.setFont(normalFont, 8);
            stream.newLineAtOffset(40, y);
            stream.showText(spec.headers().stream().collect(java.util.stream.Collectors.joining(" | ")));
            stream.endText();
            y -= 18;
            for (Map<String, Object> row : spec.rows()) {
                if (y < 40) {
                    stream.close();
                    page = new PDPage(new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()));
                    document.addPage(page);
                    stream = new PDPageContentStream(document, page);
                    y = page.getMediaBox().getHeight() - 42;
                }
                stream.beginText();
                stream.setFont(normalFont, 8);
                stream.newLineAtOffset(40, y);
                stream.showText(spec.headers().stream()
                    .map(header -> value(row, header))
                    .collect(java.util.stream.Collectors.joining(" | ")));
                stream.endText();
                y -= 14;
            }
            stream.close();
            document.save(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not create the PDF financial report.", ex);
        }
    }

    private String csvCell(Object value) {
        String text = value == null ? "" : value.toString().replace("\"", "\"\"");
        return "\"" + text.replaceAll("[\\r\\n]", " ") + "\"";
    }

    private String value(Map<String, Object> row, String header) {
        String key = header.toLowerCase().replace(" ", "_")
            .replace("&", "and").replace("-", "_");
        Object value = row.get(key);
        if (value == null) {
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(key) || entry.getKey().equalsIgnoreCase(header)) {
                    value = entry.getValue();
                    break;
                }
            }
        }
        return value == null ? "" : value.toString();
    }

    public record ReportFile(byte[] bytes, String mediaType, String filename) {
    }

    private record ReportSpec(String title, List<String> headers, List<Map<String, Object>> rows) {
    }
}
