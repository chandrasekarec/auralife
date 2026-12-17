package com.auralife.api.service;

import com.auralife.api.exception.ApiException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class BillingDocumentService {
    private final JdbcTemplate jdbc;

    public BillingDocumentService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public byte[] invoicePdf(UUID invoiceId) {
        return invoicePdf(invoiceId, null);
    }

    public byte[] invoicePdf(UUID invoiceId, UUID customerId) {
        String sql = """
            SELECT i.id,i.invoice_number,i.customer_id,c.full_name AS customer_name,c.phone_e164,
              i.case_episode_id,COALESCE(ce.primary_ailment,ce.case_ref) AS case_name,
              i.healing_plan_id,COALESCE(pt.title,p.slug) AS program_name,
              i.invoice_date,i.due_date,i.description,i.currency,i.subtotal,i.discount_amount,
              i.tax_amount,i.total_amount,
              CASE
                WHEN i.status='CANCELLED' THEN 'CANCELLED'
                WHEN COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                  WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)>0
                  AND COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                    WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                    - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                      WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)<=0 THEN 'REFUNDED'
                WHEN COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                  WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)>0 THEN 'PARTIALLY_REFUNDED'
                WHEN EXISTS (SELECT 1 FROM auralife.refund_requests r
                  WHERE r.invoice_id=i.id AND r.status IN ('PENDING_APPROVAL','PROCESSING')) THEN 'REFUND_PENDING'
                WHEN i.due_date<current_date AND i.status IN ('UNPAID','PARTIALLY_PAID','OVERDUE') THEN 'OVERDUE'
                ELSE i.status
              END AS status
            FROM auralife.invoices i JOIN auralife.customers c ON c.id=i.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id=i.case_episode_id
            LEFT JOIN auralife.healing_plans hp ON hp.id=i.healing_plan_id
            LEFT JOIN auralife.programs p ON p.id=hp.program_id
            LEFT JOIN LATERAL (
              SELECT title FROM auralife.program_translations
              WHERE program_id=p.id AND locale='en' ORDER BY locale LIMIT 1
            ) pt ON true
            WHERE i.id=?
            """;
        Object[] args = customerId == null ? new Object[]{invoiceId} : new Object[]{invoiceId, customerId};
        if (customerId != null) sql += " AND i.customer_id=?";
        Map<String,Object> invoice = jdbc.query(sql,(rs,row)->{
            Map<String,Object> m=new LinkedHashMap<>();
            m.put("id",rs.getObject("id",UUID.class));m.put("invoiceNumber",rs.getString("invoice_number"));
            m.put("customerId",rs.getObject("customer_id",UUID.class));m.put("customerName",rs.getString("customer_name"));
            m.put("mobile",rs.getString("phone_e164"));m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));
            m.put("caseName",rs.getString("case_name"));m.put("programName",rs.getString("program_name"));
            m.put("invoiceDate",rs.getObject("invoice_date",LocalDate.class));m.put("dueDate",rs.getObject("due_date",LocalDate.class));
            m.put("description",rs.getString("description"));m.put("currency",rs.getString("currency").trim());
            m.put("subtotal",rs.getBigDecimal("subtotal"));m.put("discountAmount",rs.getBigDecimal("discount_amount"));
            m.put("taxAmount",rs.getBigDecimal("tax_amount"));m.put("totalAmount",rs.getBigDecimal("total_amount"));
            m.put("status",rs.getString("status"));return m;
        },args).stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"INVOICE_NOT_FOUND","Invoice was not found."));

        List<Map<String,Object>> items=jdbc.query("""
            SELECT description,quantity,unit_price,discount_amount,tax_amount,line_total
            FROM auralife.invoice_items WHERE invoice_id=? ORDER BY created_at,id
            """,(rs,row)->{
                Map<String,Object> m=new LinkedHashMap<>();m.put("description",rs.getString("description"));
                m.put("quantity",rs.getBigDecimal("quantity"));m.put("unitPrice",rs.getBigDecimal("unit_price"));
                m.put("discountAmount",rs.getBigDecimal("discount_amount"));m.put("taxAmount",rs.getBigDecimal("tax_amount"));
                m.put("lineTotal",rs.getBigDecimal("line_total"));return m;
            },invoiceId);
        List<Map<String,Object>> adjustments=jdbc.query("""
            SELECT amount,reason FROM auralife.financial_adjustments
            WHERE source_record_id=? AND adjustment_type='RECEIVABLE'
            ORDER BY created_at,id
            """,(rs,row)->{
                Map<String,Object> m=new LinkedHashMap<>();
                m.put("amount",rs.getBigDecimal("amount"));
                m.put("reason",rs.getString("reason"));
                return m;
            },invoiceId);
        BigDecimal paid=jdbc.queryForObject("""
            SELECT COALESCE((SELECT sum(amount) FROM auralife.payments WHERE invoice_id=? AND status IN ('PAID','REFUNDED')),0)
              - COALESCE((SELECT sum(amount) FROM auralife.refund_requests WHERE invoice_id=? AND status='COMPLETED'),0)
            """,BigDecimal.class,invoiceId,invoiceId);

        List<String> lines=new ArrayList<>();
        lines.add("AURALIFE - INVOICE");
        lines.add("Invoice: "+invoice.get("invoiceNumber"));
        lines.add("Customer: "+invoice.get("customerName"));
        lines.add("Customer ID: "+invoice.get("customerId"));
        lines.add("Mobile: "+invoice.get("mobile"));
        lines.add("Case: "+invoice.get("caseName"));
        lines.add("Program: "+invoice.get("programName"));
        lines.add("Invoice date: "+invoice.get("invoiceDate")+"  Due date: "+invoice.get("dueDate"));
        lines.add("Description: "+invoice.get("description"));
        lines.add("");
        lines.add("SERVICE / QTY / UNIT PRICE / AMOUNT");
        for(Map<String,Object> item:items) {
            lines.add(item.get("description")+" / "+item.get("quantity")+" / "+money(item.get("unitPrice"))+" / "+money(item.get("lineTotal")));
        }
        for(Map<String,Object> adjustment:adjustments) {
            BigDecimal amount=(BigDecimal)adjustment.get("amount");
            String type=amount.signum()<0?"Credit adjustment":"Debit adjustment";
            lines.add(type+": "+adjustment.get("reason")+" / "+money(amount.abs()));
        }
        lines.add("");
        lines.add("Subtotal: "+money(invoice.get("subtotal")));
        lines.add("Discount: "+money(invoice.get("discountAmount")));
        lines.add("Tax: "+money(invoice.get("taxAmount")));
        lines.add("Total: "+money(invoice.get("totalAmount")));
        lines.add("Amount paid: "+money(paid));
        lines.add("Outstanding: "+money(((BigDecimal)invoice.get("totalAmount")).subtract(paid).max(BigDecimal.ZERO)));
        lines.add("Status: "+invoice.get("status"));
        lines.add("");
        lines.add("Thank you for choosing AuraLife.");
        return pdf(lines);
    }

    public byte[] receiptPdf(UUID paymentId) {
        return receiptPdf(paymentId,null);
    }

    public byte[] receiptPdf(UUID paymentId, UUID customerId) {
        Map<String,Object> settings=jdbc.queryForMap("""
            SELECT business_name,address,contact_number,email,gstin,footer_message,refund_policy,currency
            FROM auralife.receipt_settings WHERE id=1
            """);
        String sql = """
            SELECT p.id,p.customer_id,c.full_name AS customer_name,p.invoice_id,i.invoice_number,
              p.amount,p.currency,p.payment_method,p.status,p.payment_reference,p.receipt_number,
              p.paid_at,p.created_at,p.remarks,c.phone_e164,c.guest_email,
              COALESCE(u.email,'Admin') AS received_by,
              COALESCE(i.total_amount,0) AS invoice_total,
              CASE WHEN i.id IS NULL THEN 0 ELSE
                GREATEST(COALESCE(i.total_amount,0)
                  - COALESCE((SELECT sum(x.amount) FROM auralife.payments x
                              WHERE x.invoice_id=i.id AND x.status IN ('PAID','REFUNDED')),0)
                  + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                              WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0)
              END AS outstanding
            FROM auralife.payments p JOIN auralife.customers c ON c.id=p.customer_id
            LEFT JOIN auralife.invoices i ON i.id=p.invoice_id
            LEFT JOIN auralife.users u ON u.id=p.received_by
            WHERE p.id=?
            """;
        Object[] args=customerId==null?new Object[]{paymentId}:new Object[]{paymentId,customerId};
        if(customerId!=null)sql+=" AND p.customer_id=?";
        Map<String,Object> payment=jdbc.query(sql,(rs,row)->{
            Map<String,Object> m=new LinkedHashMap<>();m.put("id",rs.getObject("id",UUID.class));
            m.put("customerId",rs.getObject("customer_id",UUID.class));m.put("customerName",rs.getString("customer_name"));
            m.put("invoiceNumber",rs.getString("invoice_number"));m.put("amount",rs.getBigDecimal("amount"));
            m.put("currency",rs.getString("currency").trim());m.put("method",rs.getString("payment_method"));
            m.put("status",rs.getString("status"));m.put("paymentReference",rs.getString("payment_reference"));
            m.put("receiptNumber",rs.getString("receipt_number"));m.put("paidAt",rs.getObject("paid_at",OffsetDateTime.class));
            m.put("createdAt",rs.getObject("created_at",OffsetDateTime.class));m.put("remarks",rs.getString("remarks"));
            m.put("mobile",rs.getString("phone_e164"));m.put("email",rs.getString("guest_email"));
            m.put("receivedBy",rs.getString("received_by"));
            m.put("invoiceTotal",rs.getBigDecimal("invoice_total"));m.put("outstanding",rs.getBigDecimal("outstanding"));return m;
        },args).stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"PAYMENT_NOT_FOUND","Payment was not found."));
        if (!"PAID".equals(payment.get("status")) && !"REFUNDED".equals(payment.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT,"PAYMENT_NOT_VERIFIED","A paid receipt is not available for this payment.");
        }
        List<String> lines=List.of(
            String.valueOf(settings.get("business_name"))+" - PAYMENT RECEIPT",
            "Receipt: "+payment.get("receiptNumber"),
            "Customer: "+payment.get("customerName"),
            "Customer ID: "+payment.get("customerId"),
            "Mobile: "+payment.get("mobile"),
            "Email: "+payment.get("email"),
            "Invoice: "+payment.get("invoiceNumber"),
            "Package / Service: "+(payment.get("invoiceNumber")==null?"Not linked":"Invoice-linked service"),
            "Amount: "+money(payment.get("amount")),
            "Method: "+payment.get("method"),
            "Status: "+payment.get("status"),
            "Payment reference: "+payment.get("paymentReference"),
            "Paid at: "+payment.get("paidAt"),
            "Invoice total: "+money(payment.get("invoiceTotal")),
            "Outstanding balance: "+money(payment.get("outstanding")),
            "Received by: "+payment.get("receivedBy"),
            "Notes: "+payment.get("remarks"),
            "",
            "Business: "+settings.get("business_name"),
            "Address: "+settings.get("address"),
            "Contact: "+settings.get("contact_number")+" | "+settings.get("email"),
            "GSTIN: "+settings.get("gstin"),
            "",
            "Authorized receipt declaration: This is a payment confirmation issued by AuraLife.",
            String.valueOf(settings.get("footer_message")),
            "Refund policy: "+settings.get("refund_policy")
        );
        return pdf(lines);
    }

    private byte[] pdf(List<String> lines) {
        try(PDDocument document=new PDDocument();ByteArrayOutputStream output=new ByteArrayOutputStream()) {
            PDPage page=new PDPage(PDRectangle.A4);
            document.addPage(page);
            try(PDPageContentStream stream=new PDPageContentStream(document,page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD),16);
                stream.newLineAtOffset(50,800);
                stream.showText(safe(lines.get(0)));
                stream.endText();
                float y=770;
                for(String line:lines.subList(1,lines.size())) {
                    if(y<60) break;
                    stream.beginText();
                    stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),10);
                    stream.newLineAtOffset(50,y);
                    stream.showText(safe(line));
                    stream.endText();
                    y-=18;
                }
            }
            document.save(output);
            return output.toByteArray();
        } catch(IOException exception) {
            throw new IllegalStateException("Could not create billing PDF.",exception);
        }
    }

    private String safe(Object value) {
        return String.valueOf(value==null?"":value).replaceAll("[^\\x20-\\x7E]", " ");
    }

    private String money(Object value) {
        return "INR "+String.format("%,.2f",new BigDecimal(String.valueOf(value==null?0:value)));
    }
}
