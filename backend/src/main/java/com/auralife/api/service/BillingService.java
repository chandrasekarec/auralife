package com.auralife.api.service;

import com.auralife.api.dto.InvoiceCreateRequest;
import com.auralife.api.dto.InvoiceAdjustmentRequest;
import com.auralife.api.dto.LedgerPaymentRequest;
import com.auralife.api.dto.RefundRequest;
import com.auralife.api.exception.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BillingService {
    private final JdbcTemplate jdbc;
    private final NotificationService notifications;
    private final ReceiptService receipts;
    private final RecordLifecycleService lifecycle;
    private final AuditTrailService auditTrail;

    public BillingService(JdbcTemplate jdbc, NotificationService notifications,
        ReceiptService receipts, RecordLifecycleService lifecycle, AuditTrailService auditTrail) {
        this.jdbc = jdbc;
        this.notifications = notifications;
        this.receipts = receipts;
        this.lifecycle = lifecycle;
        this.auditTrail = auditTrail;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now(com.auralife.api.time.IndiaTime.ZONE).withDayOfMonth(1) : from;
        LocalDate end = to == null ? LocalDate.now(com.auralife.api.time.IndiaTime.ZONE) : to;
        return jdbc.queryForMap("""
            SELECT
              COALESCE((SELECT sum(amount) FROM auralife.payments WHERE status IN ('PAID','REFUNDED') AND paid_at >= ? AND paid_at < ?),0) AS collected,
              (SELECT count(*) FROM auralife.payments
                WHERE status IN ('PAID','REFUNDED') AND paid_at >= ? AND paid_at < ?) AS payment_count,
              COALESCE((SELECT sum(total_amount) FROM auralife.invoices
                WHERE invoice_date BETWEEN ? AND ? AND status<>'CANCELLED'),0) AS invoiced,
              COALESCE((SELECT sum(GREATEST(i.total_amount - COALESCE((SELECT sum(p.amount) FROM auralife.payments p WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                        + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)
                        ,0))
                        FROM auralife.invoices i WHERE i.status <> 'CANCELLED'),0) AS outstanding,
              COALESCE((SELECT sum(amount) FROM auralife.payments WHERE status='PENDING' AND created_at >= ? AND created_at < ?),0) AS pending_payments,
              COALESCE((SELECT sum(amount) FROM auralife.refund_requests WHERE status='COMPLETED' AND completed_at >= ? AND completed_at < ?),0) AS refunds,
              COALESCE((SELECT sum(amount) FROM auralife.payments WHERE status IN ('PAID','REFUNDED') AND paid_at >= ? AND paid_at < ?),0)
                - COALESCE((SELECT sum(amount) FROM auralife.refund_requests WHERE status='COMPLETED' AND completed_at >= ? AND completed_at < ?),0) AS net_revenue,
              COALESCE((
                SELECT sum(GREATEST(i.total_amount
                  - COALESCE((SELECT sum(p.amount) FROM auralife.payments p WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                  + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0))
                FROM auralife.invoices i
                WHERE i.status <> 'CANCELLED'
                  AND i.due_date < current_date
                  AND i.status IN ('UNPAID','PARTIALLY_PAID','OVERDUE','REFUND_PENDING','PARTIALLY_REFUNDED')
              ),0) AS overdue_payments,
              (SELECT count(*) FROM auralife.invoices WHERE status='OVERDUE' OR (due_date < current_date AND status IN ('UNPAID','PARTIALLY_PAID'))) AS overdue_count,
              (SELECT count(*) FROM auralife.invoices WHERE status='UNPAID' OR status='PARTIALLY_PAID') AS pending_invoice_count
            """, start.atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime(),
            end.plusDays(1).atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime(),
            start.atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime(),
            end.plusDays(1).atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime(),
            start, end, start.atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime(),
            end.plusDays(1).atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime(),
            start.atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime(),
            end.plusDays(1).atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime(),
            start.atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime(),
            end.plusDays(1).atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime(),
            start.atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime(),
            end.plusDays(1).atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> invoices(int page, int size, String search, String status) {
        int safeSize = Math.min(100, Math.max(1, size));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) { where.append(" AND i.status=? "); args.add(status); }
        if (search != null && !search.isBlank()) {
            where.append(" AND (i.invoice_number ILIKE ? OR c.full_name ILIKE ? OR c.phone_e164 ILIKE ? OR cast(c.id AS text) ILIKE ?) ");
            String term = "%" + search.trim() + "%"; args.add(term); args.add(term); args.add(term); args.add(term);
        }
        Long total = jdbc.queryForObject("SELECT count(*) FROM auralife.invoices i JOIN auralife.customers c ON c.id=i.customer_id" + where, Long.class, args.toArray());
        args.add(safeSize); args.add((long) safePage * safeSize);
        List<Map<String, Object>> rows = jdbc.query("""
            SELECT i.id, i.invoice_number, i.customer_id, i.source_appointment_id, c.full_name AS customer_name,
                   c.phone_e164, i.case_episode_id, i.healing_plan_id, i.invoice_date, i.due_date,
                   i.description, i.currency, i.subtotal, i.discount_amount, i.tax_amount,
                   i.total_amount,
                   COALESCE(ce.primary_ailment, ce.case_ref) AS case_name,
                   COALESCE(pt.title, p.slug) AS program_name,
                   CASE
                     WHEN i.status='CANCELLED' THEN 'CANCELLED'
                     WHEN COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)>0
                       AND COALESCE((SELECT sum(pay.amount) FROM auralife.payments pay WHERE pay.invoice_id=i.id AND pay.status IN ('PAID','REFUNDED')),0)
                           - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)<=0 THEN 'REFUNDED'
                     WHEN COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)>0 THEN 'PARTIALLY_REFUNDED'
                     WHEN EXISTS (SELECT 1 FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status IN ('PENDING_APPROVAL','PROCESSING')) THEN 'REFUND_PENDING'
                     WHEN i.due_date<current_date AND i.status IN ('UNPAID','PARTIALLY_PAID','OVERDUE') THEN 'OVERDUE'
                     ELSE i.status
                   END AS status,
                   GREATEST(
                     COALESCE((SELECT sum(p.amount) FROM auralife.payments p WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                     - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),
                     0
                   ) AS paid_amount
            FROM auralife.invoices i JOIN auralife.customers c ON c.id=i.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id=i.case_episode_id
            LEFT JOIN auralife.healing_plans hp ON hp.id=i.healing_plan_id
            LEFT JOIN auralife.programs p ON p.id=hp.program_id
            LEFT JOIN LATERAL (
              SELECT title FROM auralife.program_translations
              WHERE program_id=p.id AND locale='en' ORDER BY locale LIMIT 1
            ) pt ON true
            """ + where + " ORDER BY i.invoice_date DESC, i.id DESC LIMIT ? OFFSET ?",
            (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class)); item.put("invoiceNumber", rs.getString("invoice_number"));
                item.put("customerId", rs.getObject("customer_id", UUID.class)); item.put("customerName", rs.getString("customer_name"));
                item.put("sourceAppointmentId",rs.getObject("source_appointment_id",UUID.class));
                item.put("mobile", rs.getString("phone_e164")); item.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                item.put("caseName", rs.getString("case_name")); item.put("programName", rs.getString("program_name"));
                item.put("healingPlanId", rs.getObject("healing_plan_id", UUID.class)); item.put("invoiceDate", rs.getObject("invoice_date", LocalDate.class));
                item.put("dueDate", rs.getObject("due_date", LocalDate.class)); item.put("description", rs.getString("description"));
                item.put("currency", rs.getString("currency").trim()); item.put("subtotal", rs.getBigDecimal("subtotal"));
                item.put("discountAmount", rs.getBigDecimal("discount_amount")); item.put("taxAmount", rs.getBigDecimal("tax_amount"));
                item.put("totalAmount", rs.getBigDecimal("total_amount")); item.put("paidAmount", rs.getBigDecimal("paid_amount"));
                item.put("outstandingAmount", rs.getBigDecimal("total_amount").subtract(rs.getBigDecimal("paid_amount")).max(BigDecimal.ZERO));
                item.put("status", rs.getString("status")); return item;
            }, args.toArray());
        return Map.of("content", rows, "page", safePage, "size", safeSize, "totalElements", total == null ? 0L : total,
            "totalPages", total == null ? 0 : (int)Math.ceil((double) total / safeSize));
    }

    @Transactional(readOnly = true)
    public List<Map<String,Object>> payments(String status) {
        String where = status == null || status.isBlank() ? "" : " WHERE p.status=? ";
        org.springframework.jdbc.core.RowMapper<Map<String,Object>> mapper = (rs,row) -> {
            Map<String,Object> m=new LinkedHashMap<>();m.put("id",rs.getObject("id",UUID.class));m.put("customerId",rs.getObject("customer_id",UUID.class));
            m.put("customerName",rs.getString("customer_name"));m.put("invoiceId",rs.getObject("invoice_id",UUID.class));m.put("invoiceNumber",rs.getString("invoice_number"));
            m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));m.put("receivedBy",rs.getObject("received_by",UUID.class));
            m.put("receiptNumber",rs.getString("receipt_number"));m.put("remarks",rs.getString("remarks"));
            m.put("paymentReference",rs.getString("payment_reference"));m.put("amount",rs.getBigDecimal("amount"));m.put("currency",rs.getString("currency").trim());
            m.put("method",rs.getString("payment_method"));m.put("status",rs.getString("status"));m.put("paidAt",rs.getObject("paid_at",java.time.OffsetDateTime.class));return m;
        };
        String sql="""
            SELECT p.id,p.customer_id,c.full_name AS customer_name,p.invoice_id,i.invoice_number,
                p.case_episode_id,p.payment_reference,p.amount,p.currency,p.payment_method,p.status,p.paid_at,
                p.received_by,p.receipt_number,p.remarks
            FROM auralife.payments p JOIN auralife.customers c ON c.id=p.customer_id
            LEFT JOIN auralife.invoices i ON i.id=p.invoice_id
            """+where+" ORDER BY p.created_at DESC";
        return status == null || status.isBlank() ? jdbc.query(sql,mapper) : jdbc.query(sql,mapper,status);
    }

    @Transactional(readOnly = true)
    public List<Map<String,Object>> refunds(String status) {
        String where=status==null||status.isBlank()?"":" WHERE r.status=? ";
        String sql="""
            SELECT r.id,r.payment_id,r.invoice_id,p.customer_id,p.case_episode_id,r.amount,r.reason,r.refund_method,r.status,
                r.requested_by,r.approved_by,r.refund_reference,r.requested_at,r.completed_at,
                c.full_name AS customer_name,i.invoice_number,p.payment_reference
            FROM auralife.refund_requests r JOIN auralife.payments p ON p.id=r.payment_id
                JOIN auralife.customers c ON c.id=p.customer_id LEFT JOIN auralife.invoices i ON i.id=r.invoice_id
            """+where+" ORDER BY r.requested_at DESC";
        org.springframework.jdbc.core.RowMapper<Map<String,Object>> mapper=(rs,row)->{
            Map<String,Object> m=new LinkedHashMap<>();m.put("id",rs.getObject("id",UUID.class));m.put("paymentId",rs.getObject("payment_id",UUID.class));
            m.put("customerId",rs.getObject("customer_id",UUID.class));
            m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));
            m.put("invoiceId",rs.getObject("invoice_id",UUID.class));m.put("amount",rs.getBigDecimal("amount"));m.put("reason",rs.getString("reason"));
            m.put("method",rs.getString("refund_method"));m.put("status",rs.getString("status"));m.put("requestedBy",rs.getObject("requested_by",UUID.class));
            m.put("approvedBy",rs.getObject("approved_by",UUID.class));m.put("refundReference",rs.getString("refund_reference"));
            m.put("requestedAt",rs.getObject("requested_at",java.time.OffsetDateTime.class));m.put("completedAt",rs.getObject("completed_at",java.time.OffsetDateTime.class));
            m.put("customerName",rs.getString("customer_name"));m.put("invoiceNumber",rs.getString("invoice_number"));m.put("paymentReference",rs.getString("payment_reference"));return m;
        };
        return status==null||status.isBlank()?jdbc.query(sql,mapper):jdbc.query(sql,mapper,status);
    }

    @Transactional
    public Map<String, Object> createInvoice(InvoiceCreateRequest request, UUID actor) {
        if (request.dueDate() != null && request.dueDate().isBefore(request.invoiceDate())) bad("Invoice due date cannot be before its invoice date.");
        requireCustomer(request.customerId());
        if(request.sourceAppointmentId()!=null)requireBillableAppointment(request.sourceAppointmentId(),request.customerId());
        if (request.caseEpisodeId() != null) {
            requireCase(request.caseEpisodeId(), request.customerId());
        }
        if (request.healingPlanId() != null) requirePlan(request.healingPlanId(), request.customerId());
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2);
        BigDecimal discounts = amount(request.discountAmount());
        BigDecimal tax = amount(request.taxAmount());
        for (InvoiceCreateRequest.Item line : request.items()) {
            BigDecimal base = line.quantity().multiply(line.unitPrice()).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineDiscount = amount(line.discountAmount());
            BigDecimal lineTax = amount(line.taxAmount());
            if (lineDiscount.compareTo(base) > 0) bad("An item discount cannot exceed its line amount.");
            subtotal = subtotal.add(base);
            discounts = discounts.add(lineDiscount);
            tax = tax.add(lineTax);
        }
        if (discounts.compareTo(subtotal.add(tax)) > 0) bad("Invoice discount cannot exceed the invoice value.");
        BigDecimal total = subtotal.subtract(discounts).add(tax).setScale(2, RoundingMode.HALF_UP);
        if (total.signum() <= 0) bad("Invoices are not created for zero-charge bookings.");
        Long sequence = jdbc.queryForObject("SELECT nextval('auralife.invoice_number_seq')", Long.class);
        String invoiceNumber = "AL-" + request.invoiceDate().toString().replace("-", "").substring(0, 6)
            + "-" + String.format("%06d", sequence);
        UUID id = jdbc.queryForObject("""
            INSERT INTO auralife.invoices(invoice_number, customer_id, source_appointment_id, case_episode_id, healing_plan_id,
                invoice_date, due_date, description, subtotal, discount_amount, tax_amount, total_amount, created_by,
                pricing_snapshot_id)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                COALESCE(
                    (SELECT pricing_snapshot_id FROM auralife.appointments WHERE id=?),
                    (SELECT pricing_snapshot_id FROM auralife.healing_plans WHERE id=?)
                )) RETURNING id
            """, UUID.class, invoiceNumber, request.customerId(), request.sourceAppointmentId(), request.caseEpisodeId(), request.healingPlanId(),
            request.invoiceDate(), request.dueDate(), request.description().trim(), subtotal, discounts, tax, total, actor,
            request.sourceAppointmentId(), request.healingPlanId());
        for (InvoiceCreateRequest.Item line : request.items()) {
            BigDecimal lineDiscount = amount(line.discountAmount()); BigDecimal lineTax = amount(line.taxAmount());
            BigDecimal lineTotal = line.quantity().multiply(line.unitPrice()).subtract(lineDiscount).add(lineTax).setScale(2, RoundingMode.HALF_UP);
            jdbc.update("""
                INSERT INTO auralife.invoice_items(invoice_id, description, quantity, unit_price, discount_amount, tax_amount, line_total)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, line.description().trim(), line.quantity(), line.unitPrice(), lineDiscount, lineTax, lineTotal);
        }
        audit(actor, "INVOICE_CREATED", "INVOICE", id,
            Map.of("invoiceNumber", invoiceNumber, "customerId", request.customerId(), "totalAmount", total));
        return Map.of("id", id, "invoiceNumber", invoiceNumber, "totalAmount", total, "status", "UNPAID");
    }

    @Transactional
    public Map<String, Object> createMaintenanceInvoice(UUID packageId, UUID actor) {
        Map<String, Object> packageRow = jdbc.query("""
            SELECT mp.id,mp.customer_id,mp.case_episode_id,mp.package_name,
              mp.list_price,mp.discount_amount,mp.invoice_id
            FROM auralife.maintenance_packages mp
            WHERE mp.id=? FOR UPDATE
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("customerId", rs.getObject("customer_id", UUID.class));
                item.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                item.put("packageName", rs.getString("package_name"));
                item.put("listPrice", rs.getBigDecimal("list_price"));
                item.put("discountAmount", rs.getBigDecimal("discount_amount"));
                item.put("invoiceId", rs.getObject("invoice_id", UUID.class));
                return item;
            }, packageId).stream().findFirst().orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "MAINTENANCE_PACKAGE_NOT_FOUND",
                    "Maintenance package was not found."));
        if (packageRow.get("invoiceId") != null) {
            UUID invoiceId = (UUID) packageRow.get("invoiceId");
            return Map.of("id", invoiceId, "status", "EXISTING");
        }
        String name = (String) packageRow.get("packageName");
        BigDecimal price = (BigDecimal) packageRow.get("listPrice");
        BigDecimal discount = (BigDecimal) packageRow.get("discountAmount");
        Map<String, Object> invoice = createInvoice(new InvoiceCreateRequest(
            (UUID) packageRow.get("customerId"), null,
            (UUID) packageRow.get("caseEpisodeId"), null,
            LocalDate.now(com.auralife.api.time.IndiaTime.ZONE), null,
            "Maintenance package - " + name,
            List.of(new InvoiceCreateRequest.Item(name, BigDecimal.ONE, price,
                BigDecimal.ZERO, BigDecimal.ZERO)),
            discount, BigDecimal.ZERO
        ), actor);
        UUID invoiceId = (UUID) invoice.get("id");
        jdbc.update("""
            UPDATE auralife.invoices SET maintenance_package_id=?,updated_at=now()
            WHERE id=?
            """, packageId, invoiceId);
        jdbc.update("""
            UPDATE auralife.maintenance_packages SET invoice_id=?,updated_at=now()
            WHERE id=?
            """, invoiceId, packageId);
        return invoice;
    }

    @Transactional
    public Map<String, Object> recordPayment(LedgerPaymentRequest request, UUID actor, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 100) bad("A valid Idempotency-Key header is required.");
        Map<String, Object> previous = jdbc.query("""
            SELECT id, customer_id, invoice_id, case_episode_id, healing_plan_id, amount, currency,
              payment_method, status, remarks
            FROM auralife.payments WHERE idempotency_key=?
            """,
            (rs, row) -> {
                Map<String,Object> map = new LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("customerId", rs.getObject("customer_id", UUID.class));
                map.put("invoiceId", rs.getObject("invoice_id", UUID.class));
                map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                map.put("healingPlanId", rs.getObject("healing_plan_id", UUID.class));
                map.put("amount", rs.getBigDecimal("amount"));
                map.put("currency", rs.getString("currency").trim());
                map.put("paymentMethod", rs.getString("payment_method"));
                map.put("status", rs.getString("status"));
                map.put("remarks", rs.getString("remarks"));
                return map;
            }, idempotencyKey).stream().findFirst().orElse(null);
        if (previous != null) {
            String currency = request.currency() == null ? "INR" : request.currency().toUpperCase();
            if (!request.customerId().equals(previous.get("customerId"))
                || !java.util.Objects.equals(request.invoiceId(), previous.get("invoiceId"))
                || (request.caseEpisodeId() != null
                    && !request.caseEpisodeId().equals(previous.get("caseEpisodeId")))
                || (request.healingPlanId() != null
                    && !request.healingPlanId().equals(previous.get("healingPlanId")))
                || request.amount().compareTo((BigDecimal)previous.get("amount")) != 0
                || !currency.equals(previous.get("currency"))
                || !request.paymentMethod().name().equals(previous.get("paymentMethod"))
                || !java.util.Objects.equals(request.remarks(), previous.get("remarks")))
                conflict("Idempotency key was already used for a different payment.");
            return previous;
        }
        requireCustomer(request.customerId());
        UUID associatedCase=request.caseEpisodeId(); UUID associatedPlan=request.healingPlanId();
        if (request.invoiceId() != null) {
            validateInvoicePayment(request.invoiceId(), request.customerId(), request.amount());
            Map<String,Object> context=jdbc.query("SELECT case_episode_id,healing_plan_id FROM auralife.invoices WHERE id=?",
                (rs,row)->{Map<String,Object> m=new LinkedHashMap<>();m.put("caseId",rs.getObject("case_episode_id",UUID.class));m.put("planId",rs.getObject("healing_plan_id",UUID.class));return m;},request.invoiceId()).get(0);
            UUID invoiceCase=(UUID)context.get("caseId"),invoicePlan=(UUID)context.get("planId");
            if(associatedCase!=null&&invoiceCase!=null&&!associatedCase.equals(invoiceCase))bad("Case does not match the selected invoice.");
            if(associatedPlan!=null&&invoicePlan!=null&&!associatedPlan.equals(invoicePlan))bad("Package does not match the selected invoice.");
            if(invoiceCase!=null)associatedCase=invoiceCase;if(invoicePlan!=null)associatedPlan=invoicePlan;
        }
        if (associatedCase != null) requireCase(associatedCase, request.customerId());
        if (associatedPlan != null) {
            requirePlan(associatedPlan, request.customerId());
            validatePlanPayment(associatedPlan, request.amount());
        }
        String reference = "AL-PAY-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        UUID id = jdbc.queryForObject("""
            INSERT INTO auralife.payments(customer_id, case_episode_id, healing_plan_id, invoice_id,
                amount, currency, payment_method, status, payment_reference, idempotency_key, remarks,
                received_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, ?, ?, ?) RETURNING id
            """, UUID.class, request.customerId(), associatedCase, associatedPlan, request.invoiceId(),
            request.amount(), request.currency() == null ? "INR" : request.currency().toUpperCase(),
            request.paymentMethod().name(), reference, idempotencyKey, request.remarks(), actor);
        audit(actor, "PAYMENT_RECORDED_PENDING_VERIFICATION", "PAYMENT", id,
            Map.of("customerId", request.customerId(), "amount", request.amount(), "currency", request.currency() == null ? "INR" : request.currency()));
        Map<String, Object> customer = jdbc.queryForMap("""
            SELECT full_name,guest_email,phone_e164
            FROM auralife.customers WHERE id=?
            """, request.customerId());
        String customerName = (String) customer.get("full_name");
        notifications.enqueueCustomerEvent(
            request.customerId(), customerName, (String) customer.get("guest_email"),
            (String) customer.get("phone_e164"), associatedCase, id, "PAYMENT",
            "PAYMENT_ACKNOWLEDGED", "Payment acknowledgement",
            "Dear " + customerName + ", we have received your payment reference "
                + reference + " for " + request.amount() + " "
                + (request.currency() == null ? "INR" : request.currency().toUpperCase())
                + ".",
            "payment-acknowledgement:" + id,
            Map.of("customerName", customerName, "bookingId", reference));
        return Map.of("id", id, "paymentReference", reference, "receiptNumber", "", "status", "PENDING");
    }

    @Transactional
    public Map<String,Object> cancelInvoice(UUID invoiceId, String reason, UUID actor) {
        if (reason == null || reason.isBlank()) bad("A cancellation reason is required.");
        String normalizedReason = reason == null ? "" : reason.trim();
        Map<String,Object> invoice = jdbc.query("""
            SELECT i.id,i.status,
              COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                WHERE p.invoice_id=i.id AND p.status IN ('PENDING','PAID','REFUNDED')),0) AS recorded
            FROM auralife.invoices i WHERE i.id=? FOR UPDATE
            """,(rs,row)->{
                Map<String,Object> map=new LinkedHashMap<>();
                map.put("status",rs.getString("status"));
                map.put("recorded",rs.getBigDecimal("recorded"));
                return map;
            },invoiceId).stream().findFirst()
            .orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"INVOICE_NOT_FOUND","Invoice was not found."));
        if (!"UNPAID".equals(invoice.get("status")) && !"OVERDUE".equals(invoice.get("status")))
            bad("Only unpaid or overdue invoices without payments can be cancelled.");
        if (((BigDecimal)invoice.get("recorded")).signum()!=0)
            bad("Invoices with recorded payments cannot be cancelled.");
        jdbc.update("UPDATE auralife.invoices SET status='CANCELLED', updated_at=now() WHERE id=?",invoiceId);
        audit(actor,"INVOICE_CANCELLED","INVOICE",invoiceId,
            Map.of("status",invoice.get("status")),Map.of("status","CANCELLED","reason",normalizedReason));
        return Map.of("id",invoiceId,"status","CANCELLED");
    }

    @Transactional
    public Map<String, Object> verifyPayment(UUID paymentId, String transactionReference, UUID actor) {
        Map<String, Object> payment = jdbc.query("""
            SELECT id, customer_id, amount, currency, status, invoice_id, healing_plan_id, case_episode_id
            FROM auralife.payments WHERE id=? FOR UPDATE
            """, (rs, row) -> {
                Map<String,Object> map = new LinkedHashMap<>(); map.put("id",rs.getObject("id",UUID.class));
                map.put("customerId",rs.getObject("customer_id",UUID.class)); map.put("amount",rs.getBigDecimal("amount"));
                map.put("currency",rs.getString("currency").trim()); map.put("status",rs.getString("status"));
                map.put("invoiceId",rs.getObject("invoice_id",UUID.class)); map.put("healingPlanId",rs.getObject("healing_plan_id",UUID.class));
                map.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class)); return map;
            }, paymentId).stream().findFirst().orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,"PAYMENT_NOT_FOUND","Payment was not found."));
        if (!"PENDING".equals(payment.get("status"))) conflict("Only pending payments can be verified.");
        if (transactionReference == null || transactionReference.isBlank() || transactionReference.length() > 160) bad("A verified transaction reference is required.");
        String normalizedTransactionReference = transactionReference == null
            ? "" : transactionReference.trim();
        jdbc.update("UPDATE auralife.payments SET status='PAID', paid_at=now(), updated_at=now() WHERE id=?", paymentId);
        jdbc.update("""
            INSERT INTO auralife.payment_transactions(payment_id, amount, currency, transaction_reference, status, recorded_by)
            VALUES (?, ?, ?, ?, 'VERIFIED', ?)
            """, paymentId, payment.get("amount"), payment.get("currency"), normalizedTransactionReference, actor);
        if (payment.get("invoiceId") != null) {
            refreshInvoice((UUID)payment.get("invoiceId"));
            activateMaintenancePackageForInvoice((UUID) payment.get("invoiceId"), paymentId, actor);
        }
        if (payment.get("healingPlanId") != null) applyPlanPayment((UUID)payment.get("healingPlanId"), (BigDecimal)payment.get("amount"));
        audit(actor, "PAYMENT_VERIFIED", "PAYMENT", paymentId,
            Map.of("status", "PENDING"), Map.of("status", "PAID",
                "transactionReference", normalizedTransactionReference));
        Map<String,Object> receipt=receipts.ensureReceipt(paymentId,actor);
        return Map.of("id", paymentId, "status", "PAID", "receipt", receipt);
    }

    private void activateMaintenancePackageForInvoice(UUID invoiceId, UUID paymentId, UUID actor) {
        Map<String, Object> packageRow = jdbc.query("""
            SELECT mp.id,mp.status,mp.validity_days,mp.activation_date,mp.expiry_date,
              mp.used_sessions,mp.entitlement_sessions,i.status AS invoice_status
            FROM auralife.maintenance_packages mp
            JOIN auralife.invoices i ON i.id=mp.invoice_id
            WHERE i.id=? FOR UPDATE OF mp
            """, (rs, row) -> {
                Map<String, Object> value = new LinkedHashMap<>();
                value.put("id", rs.getObject("id", UUID.class));
                value.put("status", rs.getString("status"));
                value.put("validityDays", rs.getInt("validity_days"));
                value.put("activationDate", rs.getObject("activation_date", LocalDate.class));
                value.put("expiryDate", rs.getObject("expiry_date", LocalDate.class));
                value.put("usedSessions", rs.getInt("used_sessions"));
                value.put("totalSessions", rs.getInt("entitlement_sessions"));
                value.put("invoiceStatus", rs.getString("invoice_status"));
                return value;
            }, invoiceId).stream().findFirst().orElse(null);
        if (packageRow == null || !"PENDING_PAYMENT".equals(packageRow.get("status"))
            || !"PAID".equals(packageRow.get("invoiceStatus"))) {
            return;
        }
        UUID packageId = (UUID) packageRow.get("id");
        jdbc.update("""
            UPDATE auralife.maintenance_packages
            SET status='ACTIVE',
              payment_id=?,
              payment_confirmed_at=now(),
              activation_date=COALESCE(activation_date,current_date),
              expiry_date=COALESCE(expiry_date,
                COALESCE(activation_date,current_date)+validity_days),
              valid_from=COALESCE(valid_from,
                COALESCE(activation_date,current_date)::timestamptz),
              expires_at=COALESCE(expires_at,
                (COALESCE(activation_date,current_date)+validity_days)::timestamptz),
              activated_by=?,activated_at=now(),updated_at=now()
            WHERE id=? AND status='PENDING_PAYMENT'
            """, paymentId, actor, packageId);
        jdbc.update("""
            INSERT INTO auralife.maintenance_package_events(
              package_id,event_type,actor_user_id,reason,previous_value,new_value)
            VALUES (?,'PAYMENT_CONFIRMED',?,'Verified payment received',
              jsonb_build_object('status','PENDING_PAYMENT'),
              jsonb_build_object('status','ACTIVE','paymentId',?))
            """, packageId, actor, paymentId);
        audit(actor, "MAINTENANCE_PACKAGE_ACTIVATED", "MAINTENANCE_PACKAGE", packageId,
            Map.of("status", "PENDING_PAYMENT"),
            Map.of("status", "ACTIVE", "paymentId", paymentId));
    }

    @Transactional
    public Map<String, Object> requestRefund(RefundRequest request, UUID actor) {
        Map<String,Object> payment = jdbc.query("SELECT id, customer_id, invoice_id, amount, status FROM auralife.payments WHERE id=? FOR UPDATE",
            (rs,row) -> { Map<String,Object> m=new LinkedHashMap<>(); m.put("customerId",rs.getObject("customer_id",UUID.class)); m.put("invoiceId",rs.getObject("invoice_id",UUID.class)); m.put("amount",rs.getBigDecimal("amount"));m.put("status",rs.getString("status"));return m; }, request.paymentId())
            .stream().findFirst().orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,"PAYMENT_NOT_FOUND","Payment was not found."));
        if (!"PAID".equals(payment.get("status"))) bad("Refunds can only be requested against verified payments.");
        BigDecimal reserved = jdbc.queryForObject("SELECT COALESCE(sum(amount),0) FROM auralife.refund_requests WHERE payment_id=? AND status IN ('PENDING_APPROVAL','PROCESSING','COMPLETED')",BigDecimal.class,request.paymentId());
        if (reserved.add(request.amount()).compareTo((BigDecimal)payment.get("amount")) > 0) bad("Refund amount exceeds the remaining refundable amount.");
        UUID refundId = jdbc.queryForObject("""
            INSERT INTO auralife.refund_requests(payment_id, invoice_id, amount, reason, refund_method, requested_by)
            VALUES (?, ?, ?, ?, ?, ?) RETURNING id
            """,UUID.class,request.paymentId(),payment.get("invoiceId"),request.amount(),request.reason().trim(),request.refundMethod().trim(),actor);
        if (payment.get("invoiceId") != null) {
            UUID invoiceId = (UUID) payment.get("invoiceId");
            refreshInvoice(invoiceId);
            syncMaintenanceRefundState(invoiceId, actor);
        }
        audit(actor,"REFUND_REQUESTED","REFUND",refundId,null,Map.of("paymentId",request.paymentId(),"amount",request.amount(),"status","PENDING_APPROVAL"));
        return Map.of("id",refundId,"status","PENDING_APPROVAL");
    }

    @Transactional
    public Map<String, Object> updateRefund(UUID refundId, String status, String reference, UUID actor) {
        Map<String,Object> refund = jdbc.query("SELECT r.id, r.payment_id, r.invoice_id, r.amount, r.reason, r.status, p.healing_plan_id FROM auralife.refund_requests r JOIN auralife.payments p ON p.id=r.payment_id WHERE r.id=? FOR UPDATE OF r, p",
            (rs,row)->{Map<String,Object> m=new LinkedHashMap<>();m.put("paymentId",rs.getObject("payment_id",UUID.class));m.put("invoiceId",rs.getObject("invoice_id",UUID.class));m.put("amount",rs.getBigDecimal("amount"));m.put("reason",rs.getString("reason"));m.put("status",rs.getString("status"));m.put("healingPlanId",rs.getObject("healing_plan_id",UUID.class));return m;},refundId)
            .stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"REFUND_NOT_FOUND","Refund request was not found."));
        String current=(String)refund.get("status");
        if ("PROCESSING".equals(status) && "PENDING_APPROVAL".equals(current)) {
            jdbc.update("UPDATE auralife.refund_requests SET status='PROCESSING', approved_by=?, updated_at=now() WHERE id=?",actor,refundId);
        } else if ("REJECTED".equals(status) && "PENDING_APPROVAL".equals(current)) {
            jdbc.update("UPDATE auralife.refund_requests SET status='REJECTED', approved_by=?, updated_at=now() WHERE id=?",actor,refundId);
        } else if ("COMPLETED".equals(status) && "PROCESSING".equals(current)) {
            if (reference == null || reference.isBlank() || reference.length()>160) bad("A verified refund reference is required to complete a refund.");
            String normalizedReference = reference == null ? "" : reference.trim();
            jdbc.update("UPDATE auralife.refund_requests SET status='COMPLETED', refund_reference=?, completed_at=now(), updated_at=now() WHERE id=?",normalizedReference,refundId);
            UUID adjustmentId=jdbc.queryForObject("""
                INSERT INTO auralife.financial_adjustments(
                  adjustment_type,source_record_id,amount,reason,actor_id)
                VALUES ('REFUND', ?, ?, ?, ?)
                RETURNING id
                """, UUID.class, refundId, refund.get("amount"), refund.get("reason"), actor);
            lifecycle.createFinalized("FINANCIAL_ADJUSTMENT",adjustmentId,actor,
                Map.of("adjustmentType","REFUND","sourceRecordId",refundId,
                    "amount",refund.get("amount"),"reason",refund.get("reason")),
                "Completed refund adjustment recorded.");
            UUID paymentId=(UUID)refund.get("paymentId");
            if (refund.get("healingPlanId") != null) {
                jdbc.update("""
                    UPDATE auralife.healing_plans SET
                      total_paid=GREATEST(COALESCE(total_paid,0)-?,0),
                      outstanding_balance=COALESCE(outstanding_balance,0)+?,
                      status=CASE WHEN GREATEST(COALESCE(total_paid,0)-?,0)=0 THEN 'PENDING_PAYMENT' ELSE status END,
                      updated_at=now() WHERE id=?
                    """,refund.get("amount"),refund.get("amount"),refund.get("amount"),refund.get("healingPlanId"));
            }
            BigDecimal paid=jdbc.queryForObject("SELECT amount FROM auralife.payments WHERE id=?",BigDecimal.class,paymentId);
            BigDecimal refunded=jdbc.queryForObject("SELECT COALESCE(sum(amount),0) FROM auralife.refund_requests WHERE payment_id=? AND status='COMPLETED'",BigDecimal.class,paymentId);
            if (refunded.compareTo(paid)>=0) jdbc.update("UPDATE auralife.payments SET status='REFUNDED', updated_at=now() WHERE id=?",paymentId);
            jdbc.update("""
                UPDATE auralife.payment_receipts r SET receipt_status=CASE
                  WHEN ? >= ? THEN 'REFUNDED' ELSE 'PARTIALLY_REFUNDED' END,
                  updated_at=now()
                FROM auralife.payments p
                WHERE r.payment_id=p.id AND p.id=?
                """, refunded, paid, paymentId);
        } else conflict("Refund status transition is not allowed.");
        if (refund.get("invoiceId") != null) {
            UUID invoiceId = (UUID) refund.get("invoiceId");
            refreshInvoice(invoiceId);
            syncMaintenanceRefundState(invoiceId, actor);
        }
        audit(actor,"REFUND_"+status,"REFUND",refundId,Map.of("status",current),Map.of("status",status));
        return Map.of("id",refundId,"status",status);
    }

    private void syncMaintenanceRefundState(UUID invoiceId, UUID actor) {
        Map<String, Object> packageRow = jdbc.query("""
            SELECT mp.id,mp.status,mp.final_amount,mp.used_sessions,mp.entitlement_sessions,
              mp.expiry_date
            FROM auralife.maintenance_packages mp
            WHERE mp.invoice_id=? FOR UPDATE
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("status", rs.getString("status"));
                item.put("finalAmount", rs.getBigDecimal("final_amount"));
                item.put("usedSessions", rs.getInt("used_sessions"));
                item.put("totalSessions", rs.getInt("entitlement_sessions"));
                item.put("expiryDate", rs.getObject("expiry_date", LocalDate.class));
                return item;
            }, invoiceId).stream().findFirst().orElse(null);
        if (packageRow == null) return;

        BigDecimal completedRefunds = jdbc.queryForObject("""
            SELECT COALESCE(sum(amount),0) FROM auralife.refund_requests
            WHERE invoice_id=? AND status='COMPLETED'
            """, BigDecimal.class, invoiceId);
        Long pendingRefunds = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.refund_requests
            WHERE invoice_id=? AND status IN ('PENDING_APPROVAL','PROCESSING')
            """, Long.class, invoiceId);
        String oldStatus = (String) packageRow.get("status");
        String nextStatus = oldStatus;
        if (pendingRefunds != null && pendingRefunds > 0) {
            nextStatus = "REFUND_PENDING";
        } else if (completedRefunds.compareTo((BigDecimal) packageRow.get("finalAmount")) >= 0) {
            nextStatus = "REFUNDED";
        } else if ("REFUND_PENDING".equals(oldStatus)) {
            LocalDate expiry = (LocalDate) packageRow.get("expiryDate");
            if (expiry != null && expiry.isBefore(LocalDate.now(
                com.auralife.api.time.IndiaTime.ZONE))) {
                nextStatus = "EXPIRED";
            } else if (((Number) packageRow.get("usedSessions")).intValue()
                >= ((Number) packageRow.get("totalSessions")).intValue()) {
                nextStatus = "FULLY_UTILIZED";
            } else {
                nextStatus = "ACTIVE";
            }
        }
        if (oldStatus.equals(nextStatus)) return;
        UUID packageId = (UUID) packageRow.get("id");
        jdbc.update("UPDATE auralife.maintenance_packages SET status=?,updated_at=now() WHERE id=?",
            nextStatus, packageId);
        jdbc.update("""
            INSERT INTO auralife.maintenance_package_events(
              package_id,event_type,actor_user_id,reason,previous_value,new_value)
            VALUES (?,'REFUND_STATUS_CHANGED',?,'Billing refund status synchronized',
              jsonb_build_object('status',?),jsonb_build_object('status',?))
            """, packageId, actor, oldStatus, nextStatus);
        audit(actor, "MAINTENANCE_PACKAGE_REFUND_STATUS_CHANGED", "MAINTENANCE_PACKAGE",
            packageId, Map.of("status", oldStatus), Map.of("status", nextStatus));
    }

    @Transactional(readOnly = true)
    public Map<String,Object> ledger(int page,int size,LocalDate from,LocalDate to,String search,String method,String status,UUID caseEpisodeId) {
        int safeSize=Math.min(100,Math.max(1,size)); int safePage=Math.max(0,page);
        String sql="""
            WITH events AS (
              SELECT i.invoice_date::timestamptz AS happened_at, i.id AS transaction_id,
                i.customer_id, c.full_name AS customer_name,
                i.invoice_number, 'INVOICE_CHARGE'::text AS transaction_type,
                i.total_amount - COALESCE((SELECT sum(a.amount)
                  FROM auralife.financial_adjustments a
                  WHERE a.source_record_id=i.id AND a.adjustment_type='RECEIVABLE'),0) AS debit,
                0::numeric AS credit, NULL::text AS method, i.invoice_number AS reference, i.status,
                i.description, i.created_by AS recorded_by, i.case_episode_id
              FROM auralife.invoices i JOIN auralife.customers c ON c.id=i.customer_id WHERE i.status<>'CANCELLED'
              UNION ALL
              SELECT p.paid_at, p.id, p.customer_id, c.full_name, i.invoice_number, 'PAYMENT_CREDIT', 0::numeric,
                p.amount, p.payment_method, COALESCE(pt.transaction_reference,p.payment_reference), p.status,
                'Payment received', pt.recorded_by, p.case_episode_id
              FROM auralife.payments p JOIN auralife.customers c ON c.id=p.customer_id
                LEFT JOIN auralife.invoices i ON i.id=p.invoice_id
                LEFT JOIN LATERAL (SELECT transaction_reference,recorded_by FROM auralife.payment_transactions WHERE payment_id=p.id ORDER BY recorded_at DESC LIMIT 1) pt ON true
              WHERE p.status IN ('PAID','REFUNDED')
              UNION ALL
              SELECT r.completed_at,r.id,p.customer_id,c.full_name,i.invoice_number,'REFUND_DEBIT',r.amount,0::numeric,
                r.refund_method,r.refund_reference,r.status,r.reason,r.approved_by,p.case_episode_id
              FROM auralife.refund_requests r JOIN auralife.payments p ON p.id=r.payment_id
                JOIN auralife.customers c ON c.id=p.customer_id LEFT JOIN auralife.invoices i ON i.id=r.invoice_id
              WHERE r.status='COMPLETED'
              UNION ALL
              SELECT a.created_at,a.id,i.customer_id,c.full_name,i.invoice_number,
                'RECEIVABLE_ADJUSTMENT',GREATEST(a.amount,0),GREATEST(-a.amount,0),
                NULL,'AL-ADJ-' || upper(substr(replace(a.id::text,'-',''),1,16)),
                'POSTED',a.reason,a.actor_id,i.case_episode_id
              FROM auralife.financial_adjustments a
                JOIN auralife.invoices i ON i.id=a.source_record_id
                JOIN auralife.customers c ON c.id=i.customer_id
              WHERE a.adjustment_type='RECEIVABLE'
            ), balances AS (
              SELECT e.*, sum(e.debit-e.credit) OVER (
                PARTITION BY e.customer_id
                ORDER BY e.happened_at, e.reference, e.transaction_id
                ROWS UNBOUNDED PRECEDING) AS running_balance
              FROM events e
            ) SELECT * FROM balances WHERE happened_at IS NOT NULL
            """;
        List<Object> args=new ArrayList<>(); StringBuilder filter=new StringBuilder();
        if(from!=null){filter.append(" AND happened_at >= ? ");args.add(from.atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime());}
        if(to!=null){filter.append(" AND happened_at < ? ");args.add(to.plusDays(1).atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime());}
        if(method!=null&&!method.isBlank()){filter.append(" AND method=? ");args.add(method);}
        if(status!=null&&!status.isBlank()){filter.append(" AND status=? ");args.add(status);}
        if(caseEpisodeId!=null){filter.append(" AND case_episode_id=? ");args.add(caseEpisodeId);}
        if(search!=null&&!search.isBlank()){filter.append(" AND (customer_name ILIKE ? OR cast(customer_id AS text) ILIKE ? OR COALESCE(invoice_number,'') ILIKE ? OR COALESCE(reference,'') ILIKE ? OR cast(transaction_id AS text) ILIKE ?) ");String term="%"+search.trim()+"%";args.add(term);args.add(term);args.add(term);args.add(term);args.add(term);}
        Long total=jdbc.queryForObject("SELECT count(*) FROM ("+sql+") q WHERE 1=1 "+filter,Long.class,args.toArray());
        args.add(safeSize);args.add((long)safePage*safeSize);
        List<Map<String,Object>> rows=jdbc.query("SELECT * FROM ("+sql+") q WHERE 1=1 "+filter+" ORDER BY happened_at DESC, reference DESC, transaction_id DESC LIMIT ? OFFSET ?",(rs,row)->{
            Map<String,Object> m=new LinkedHashMap<>();m.put("date",rs.getObject("happened_at",java.time.OffsetDateTime.class));m.put("transactionId",rs.getObject("transaction_id",UUID.class));m.put("customerId",rs.getObject("customer_id",UUID.class));m.put("customerName",rs.getString("customer_name"));m.put("invoiceNumber",rs.getString("invoice_number"));m.put("type",rs.getString("transaction_type"));m.put("debit",rs.getBigDecimal("debit"));m.put("credit",rs.getBigDecimal("credit"));m.put("balance",rs.getBigDecimal("running_balance"));m.put("method",rs.getString("method"));m.put("reference",rs.getString("reference"));m.put("status",rs.getString("status"));m.put("description",rs.getString("description"));m.put("recordedBy",rs.getObject("recorded_by",UUID.class));m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));return m;
        },args.toArray());
        return Map.of("content",rows,"page",safePage,"size",safeSize,"totalElements",total==null?0L:total,"totalPages",total==null?0:(int)Math.ceil((double)total/safeSize));
    }

    @Transactional(readOnly = true)
    public Map<String,Object> ledger(int page,int size,LocalDate from,LocalDate to,String search,String method,String status) {
        return ledger(page,size,from,to,search,method,status,null);
    }

    @Transactional(readOnly = true)
    public Map<String,Object> invoiceDetail(UUID invoiceId) {
        Map<String,Object> invoice=jdbc.query("""
            SELECT i.id,i.invoice_number,i.customer_id,i.source_appointment_id,c.full_name AS customer_name,c.phone_e164,
              i.case_episode_id,i.healing_plan_id,i.invoice_date,i.due_date,i.description,i.currency,
              COALESCE(ce.primary_ailment,ce.case_ref) AS case_name,
              COALESCE(pt.title,p.slug) AS program_name,
              i.subtotal,i.discount_amount,i.tax_amount,i.total_amount,
              GREATEST(COALESCE((SELECT sum(p.amount) FROM auralife.payments p WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0) AS paid_amount,
              CASE
                WHEN i.status='CANCELLED' THEN 'CANCELLED'
                WHEN COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)>0
                  AND COALESCE((SELECT sum(p.amount) FROM auralife.payments p WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                    - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)<=0 THEN 'REFUNDED'
                WHEN COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)>0 THEN 'PARTIALLY_REFUNDED'
                WHEN EXISTS (SELECT 1 FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status IN ('PENDING_APPROVAL','PROCESSING')) THEN 'REFUND_PENDING'
                WHEN i.due_date<current_date AND i.status IN ('UNPAID','PARTIALLY_PAID','OVERDUE') THEN 'OVERDUE'
                ELSE i.status
              END AS status,i.created_at
            FROM auralife.invoices i JOIN auralife.customers c ON c.id=i.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id=i.case_episode_id
            LEFT JOIN auralife.healing_plans hp ON hp.id=i.healing_plan_id
            LEFT JOIN auralife.programs p ON p.id=hp.program_id
            LEFT JOIN LATERAL (
              SELECT title FROM auralife.program_translations
              WHERE program_id=p.id AND locale='en' ORDER BY locale LIMIT 1
            ) pt ON true
            WHERE i.id=?
            """,(rs,row)->{Map<String,Object> m=new LinkedHashMap<>();
                m.put("id",rs.getObject("id",UUID.class));m.put("invoiceNumber",rs.getString("invoice_number"));
                m.put("customerId",rs.getObject("customer_id",UUID.class));m.put("customerName",rs.getString("customer_name"));m.put("sourceAppointmentId",rs.getObject("source_appointment_id",UUID.class));
                m.put("mobile",rs.getString("phone_e164"));m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));
                m.put("caseName",rs.getString("case_name"));m.put("programName",rs.getString("program_name"));
                m.put("healingPlanId",rs.getObject("healing_plan_id",UUID.class));m.put("invoiceDate",rs.getObject("invoice_date",LocalDate.class));
                m.put("dueDate",rs.getObject("due_date",LocalDate.class));m.put("description",rs.getString("description"));m.put("currency",rs.getString("currency").trim());
                m.put("subtotal",rs.getBigDecimal("subtotal"));m.put("discountAmount",rs.getBigDecimal("discount_amount"));m.put("taxAmount",rs.getBigDecimal("tax_amount"));
                m.put("totalAmount",rs.getBigDecimal("total_amount"));m.put("paidAmount",rs.getBigDecimal("paid_amount"));
                m.put("outstandingAmount",rs.getBigDecimal("total_amount").subtract(rs.getBigDecimal("paid_amount")).max(BigDecimal.ZERO));
                m.put("status",rs.getString("status"));m.put("createdAt",rs.getObject("created_at",java.time.OffsetDateTime.class));return m;
            },invoiceId).stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"INVOICE_NOT_FOUND","Invoice was not found."));
        invoice.put("items",jdbc.query("SELECT id,description,quantity,unit_price,discount_amount,tax_amount,line_total FROM auralife.invoice_items WHERE invoice_id=? ORDER BY created_at,id",(rs,row)->{
            Map<String,Object> item=new LinkedHashMap<>();item.put("id",rs.getObject("id",UUID.class));item.put("description",rs.getString("description"));item.put("quantity",rs.getBigDecimal("quantity"));item.put("unitPrice",rs.getBigDecimal("unit_price"));item.put("discountAmount",rs.getBigDecimal("discount_amount"));item.put("taxAmount",rs.getBigDecimal("tax_amount"));item.put("lineTotal",rs.getBigDecimal("line_total"));return item;
        },invoiceId));
        invoice.put("adjustments",jdbc.query("""
            SELECT id,amount,reason,created_at,actor_id
            FROM auralife.financial_adjustments
            WHERE source_record_id=? AND adjustment_type='RECEIVABLE'
            ORDER BY created_at,id
            """,(rs,row)->{
                Map<String,Object> adjustment=new LinkedHashMap<>();
                adjustment.put("id",rs.getObject("id",UUID.class));
                adjustment.put("amount",rs.getBigDecimal("amount"));
                adjustment.put("reason",rs.getString("reason"));
                adjustment.put("createdAt",rs.getObject("created_at",java.time.OffsetDateTime.class));
                adjustment.put("recordedBy",rs.getObject("actor_id",UUID.class));
                return adjustment;
            },invoiceId));
        invoice.put("payments",jdbc.query("SELECT id,amount,currency,payment_method,status,payment_reference,paid_at FROM auralife.payments WHERE invoice_id=? ORDER BY created_at",(rs,row)->{
            Map<String,Object> p=new LinkedHashMap<>();p.put("id",rs.getObject("id",UUID.class));p.put("amount",rs.getBigDecimal("amount"));p.put("currency",rs.getString("currency").trim());p.put("method",rs.getString("payment_method"));p.put("status",rs.getString("status"));p.put("reference",rs.getString("payment_reference"));p.put("paidAt",rs.getObject("paid_at",java.time.OffsetDateTime.class));return p;
        },invoiceId));
        return invoice;
    }

    @Transactional(readOnly = true)
    public Map<String,Object> customerLedger(UUID customerId) {
        Map<String,Object> customer=new LinkedHashMap<>(jdbc.query("SELECT id,full_name,phone_e164 FROM auralife.customers WHERE id=?",
            (rs,row)->Map.<String,Object>of("id",rs.getObject("id",UUID.class),"name",rs.getString("full_name"),"mobile",rs.getString("phone_e164")),customerId)
            .stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"CUSTOMER_NOT_FOUND","Customer was not found.")));
        Map<String,Object> totals=jdbc.queryForMap("""
            SELECT COALESCE((SELECT sum(total_amount) FROM auralife.invoices WHERE customer_id=? AND status<>'CANCELLED'),0) AS invoiced,
              COALESCE((SELECT sum(amount) FROM auralife.payments WHERE customer_id=? AND status IN ('PAID','REFUNDED')),0)
                - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r JOIN auralife.payments p ON p.id=r.payment_id WHERE p.customer_id=? AND r.status='COMPLETED'),0) AS paid,
              COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r JOIN auralife.payments p ON p.id=r.payment_id WHERE p.customer_id=? AND r.status='COMPLETED'),0) AS refund_total,
              COALESCE((SELECT sum(amount) FROM auralife.payments WHERE customer_id=? AND status='PENDING'),0) AS pending,
              (SELECT max(paid_at) FROM auralife.payments
                WHERE customer_id=? AND status IN ('PAID','REFUNDED')) AS last_payment_date,
              COALESCE((
                SELECT sum(GREATEST(i.total_amount
                  - COALESCE((SELECT sum(p.amount) FROM auralife.payments p WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                  + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0))
                FROM auralife.invoices i WHERE i.customer_id=? AND i.status<>'CANCELLED'
              ),0) AS outstanding,
              COALESCE((
                SELECT sum(GREATEST(i.total_amount
                  - COALESCE((SELECT sum(p.amount) FROM auralife.payments p WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                  + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0))
                FROM auralife.invoices i WHERE i.customer_id=? AND i.status<>'CANCELLED'
                  AND i.due_date<current_date
                  AND i.status IN ('UNPAID','PARTIALLY_PAID','OVERDUE','REFUND_PENDING','PARTIALLY_REFUNDED')
              ),0) AS overdue
            """,customerId,customerId,customerId,customerId,customerId,customerId,customerId,customerId);
        customer.putAll(totals);
        customer.put("lastPaymentDate", totals.get("last_payment_date"));
        customer.put("invoices",invoices(0,100,customerId.toString(),null).get("content"));
        customer.put("transactions",ledger(0,100,null,null,customerId.toString(),null,null,null).get("content"));
        customer.put("payments",jdbc.query("""
            SELECT p.id,p.customer_id,p.invoice_id,i.invoice_number,p.case_episode_id,p.amount,p.currency,
              p.payment_method,p.status,p.payment_reference,p.receipt_number,p.received_by,p.remarks,p.paid_at,p.created_at
            FROM auralife.payments p LEFT JOIN auralife.invoices i ON i.id=p.invoice_id
            WHERE p.customer_id=? ORDER BY COALESCE(p.paid_at,p.created_at) DESC
            """,(rs,row)->{
                Map<String,Object> m=new LinkedHashMap<>();m.put("id",rs.getObject("id",UUID.class));m.put("customerId",rs.getObject("customer_id",UUID.class));
                m.put("invoiceId",rs.getObject("invoice_id",UUID.class));m.put("invoiceNumber",rs.getString("invoice_number"));m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));
                m.put("amount",rs.getBigDecimal("amount"));m.put("currency",rs.getString("currency").trim());m.put("method",rs.getString("payment_method"));m.put("status",rs.getString("status"));
                m.put("paymentReference",rs.getString("payment_reference"));m.put("receiptNumber",rs.getString("receipt_number"));m.put("receivedBy",rs.getObject("received_by",UUID.class));
                m.put("remarks",rs.getString("remarks"));m.put("paidAt",rs.getObject("paid_at",java.time.OffsetDateTime.class));m.put("createdAt",rs.getObject("created_at",java.time.OffsetDateTime.class));return m;
            },customerId));
        customer.put("refunds",refunds(null).stream().filter(r -> customerId.equals(r.get("customerId"))).toList());
        customer.put("caseSummaries",jdbc.query("""
            SELECT ce.id AS case_episode_id, ce.case_ref,
              COALESCE(ce.primary_ailment,ce.case_ref) AS case_name,
              COALESCE((SELECT sum(i.total_amount) FROM auralife.invoices i WHERE i.case_episode_id=ce.id AND i.status<>'CANCELLED'),0) AS billed,
              COALESCE((SELECT sum(p.amount) FROM auralife.payments p WHERE p.case_episode_id=ce.id AND p.status IN ('PAID','REFUNDED')),0)
                - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r JOIN auralife.payments p ON p.id=r.payment_id WHERE p.case_episode_id=ce.id AND r.status='COMPLETED'),0) AS paid,
              COALESCE((
                SELECT sum(GREATEST(i.total_amount
                  - COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                    WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                  + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                    WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0))
                FROM auralife.invoices i
                WHERE i.case_episode_id=ce.id AND i.status<>'CANCELLED'
              ),0) AS outstanding
            FROM auralife.case_episodes ce WHERE ce.customer_id=? ORDER BY ce.start_date DESC,ce.created_at DESC
            """,(rs,row)->{
                Map<String,Object> m=new LinkedHashMap<>();m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));m.put("caseRef",rs.getString("case_ref"));m.put("caseName",rs.getString("case_name"));m.put("billed",rs.getBigDecimal("billed"));m.put("paid",rs.getBigDecimal("paid"));m.put("outstanding",rs.getBigDecimal("outstanding"));return m;
            },customerId));
        return customer;
    }

    @Transactional
    public Map<String,Object> recordAdjustment(InvoiceAdjustmentRequest request,UUID actor) {
        if(request.amount().compareTo(BigDecimal.ZERO)==0)bad("Adjustment amount cannot be zero.");
        Map<String,Object> invoice=jdbc.query("""
            SELECT id,subtotal,total_amount,status FROM auralife.invoices WHERE id=? FOR UPDATE
            """,(rs,row)->{Map<String,Object> m=new LinkedHashMap<>();m.put("id",rs.getObject("id",UUID.class));m.put("subtotal",rs.getBigDecimal("subtotal"));m.put("total",rs.getBigDecimal("total_amount"));m.put("status",rs.getString("status"));return m;},request.invoiceId())
            .stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"INVOICE_NOT_FOUND","Invoice was not found."));
        BigDecimal subtotal=(BigDecimal)invoice.get("subtotal");BigDecimal total=(BigDecimal)invoice.get("total");
        if ("CANCELLED".equals(invoice.get("status"))) bad("Cancelled invoices cannot be adjusted.");
        if(subtotal.add(request.amount()).signum()<0||total.add(request.amount()).signum()<0)
            bad("Adjustment would create a negative invoice amount.");
        jdbc.update("UPDATE auralife.invoices SET subtotal=subtotal+?, total_amount=total_amount+?, updated_at=now() WHERE id=?",request.amount(),request.amount(),request.invoiceId());
        UUID adjustmentId=jdbc.queryForObject("""
            INSERT INTO auralife.financial_adjustments(adjustment_type,source_record_id,amount,reason,actor_id)
            VALUES ('RECEIVABLE', ?, ?, ?, ?)
            RETURNING id
            """,UUID.class,request.invoiceId(),request.amount(),request.reason().trim(),actor);
        lifecycle.createFinalized("FINANCIAL_ADJUSTMENT",adjustmentId,actor,
            Map.of("adjustmentType","RECEIVABLE","sourceRecordId",request.invoiceId(),
                "amount",request.amount(),"reason",request.reason().trim()),
            "Invoice adjustment recorded.");
        refreshInvoice(request.invoiceId());
        audit(actor,"INVOICE_ADJUSTMENT_RECORDED","INVOICE",request.invoiceId(),
            Map.of("subtotal",subtotal,"total",total),Map.of("subtotal",subtotal.add(request.amount()),"total",total.add(request.amount()),"reason",request.reason().trim()));
        return Map.of("id",request.invoiceId(),"adjustmentAmount",request.amount(),"status",invoice.get("status"));
    }

    private void validateInvoicePayment(UUID invoiceId,UUID customerId,BigDecimal amount){
        Map<String,Object> invoice=jdbc.query("SELECT customer_id,total_amount,status FROM auralife.invoices WHERE id=? FOR UPDATE",(rs,row)->Map.<String,Object>of("customerId",rs.getObject("customer_id",UUID.class),"total",rs.getBigDecimal("total_amount"),"status",rs.getString("status")),invoiceId).stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"INVOICE_NOT_FOUND","Invoice was not found."));
        if(!customerId.equals(invoice.get("customerId")))bad("Invoice does not belong to this customer.");
        if("CANCELLED".equals(invoice.get("status")))bad("Cancelled invoices cannot receive payments.");
        BigDecimal paid=jdbc.queryForObject("""
            SELECT COALESCE((SELECT sum(amount) FROM auralife.payments WHERE invoice_id=? AND status IN ('PAID','PENDING','REFUNDED')),0)
              - COALESCE((SELECT sum(amount) FROM auralife.refund_requests WHERE invoice_id=? AND status='COMPLETED'),0)
            """,BigDecimal.class,invoiceId,invoiceId);
        if(paid.add(amount).compareTo((BigDecimal)invoice.get("total"))>0)bad("Payment exceeds the invoice outstanding amount.");
    }
    private void validatePlanPayment(UUID planId,BigDecimal amount){
        Map<String,Object> plan=jdbc.query("SELECT package_total,total_paid,status FROM auralife.healing_plans WHERE id=? FOR UPDATE",(rs,row)->Map.<String,Object>of("total",rs.getBigDecimal("package_total")==null?BigDecimal.ZERO:rs.getBigDecimal("package_total"),"paid",rs.getBigDecimal("total_paid")==null?BigDecimal.ZERO:rs.getBigDecimal("total_paid"),"status",rs.getString("status")),planId).stream().findFirst().orElseThrow();
        if ("CANCELLED".equals(plan.get("status"))) bad("Cancelled packages cannot receive payments.");
        BigDecimal pending=jdbc.queryForObject("SELECT COALESCE(sum(amount),0) FROM auralife.payments WHERE healing_plan_id=? AND status='PENDING'",BigDecimal.class,planId);
        BigDecimal outstanding=((BigDecimal)plan.get("total")).subtract((BigDecimal)plan.get("paid")).subtract(pending);
        if(outstanding.signum()<=0||amount.compareTo(outstanding)>0)bad("Payment exceeds the package outstanding balance.");
    }
    private void refreshInvoice(UUID id){
        jdbc.update("""
            UPDATE auralife.invoices i SET status=CASE
              WHEN i.status='CANCELLED' THEN 'CANCELLED'
              WHEN COALESCE(f.refunded,0)>0
                AND COALESCE(f.paid,0)-COALESCE(f.refunded,0)<=0 THEN 'REFUNDED'
              WHEN COALESCE(f.refunded,0)>0 THEN 'PARTIALLY_REFUNDED'
              WHEN COALESCE(f.pending,0)>0 THEN 'REFUND_PENDING'
              WHEN i.due_date<current_date AND COALESCE(f.paid,0)<i.total_amount THEN 'OVERDUE'
              WHEN COALESCE(f.paid,0)>=i.total_amount THEN 'PAID'
              WHEN COALESCE(f.paid,0)>0 THEN 'PARTIALLY_PAID'
              ELSE 'UNPAID'
            END, updated_at=now()
            FROM (
              SELECT
                COALESCE((SELECT sum(amount) FROM auralife.payments WHERE invoice_id=? AND status IN ('PAID','REFUNDED')),0) AS paid,
                COALESCE((SELECT sum(amount) FROM auralife.refund_requests WHERE invoice_id=? AND status='COMPLETED'),0) AS refunded,
                COALESCE((SELECT count(*) FROM auralife.refund_requests WHERE invoice_id=? AND status IN ('PENDING_APPROVAL','PROCESSING')),0) AS pending
            ) f
            WHERE i.id=?
            """,id,id,id,id);
    }
    private void applyPlanPayment(UUID planId,BigDecimal amount){
        jdbc.update("""
            UPDATE auralife.healing_plans SET total_paid=COALESCE(total_paid,0)+?,
              outstanding_balance=GREATEST(COALESCE(package_total,0)-(COALESCE(total_paid,0)+?),0),
              status=CASE WHEN COALESCE(package_total,0)<=COALESCE(total_paid,0)+? THEN 'ACTIVE' ELSE 'PENDING_PAYMENT' END,
              payment_verified_at=CASE WHEN COALESCE(package_total,0)<=COALESCE(total_paid,0)+? THEN now() ELSE NULL END,
              updated_at=now() WHERE id=?
            """,amount,amount,amount,amount,planId);
    }
    private void requireCustomer(UUID id){Integer n=jdbc.queryForObject("SELECT count(*) FROM auralife.customers WHERE id=?",Integer.class,id);if(n==null||n==0)throw new ApiException(HttpStatus.NOT_FOUND,"CUSTOMER_NOT_FOUND","Customer was not found.");}
    private void requireCase(UUID caseId,UUID customerId){Integer n=jdbc.queryForObject("SELECT count(*) FROM auralife.case_episodes WHERE id=? AND customer_id=?",Integer.class,caseId,customerId);if(n==null||n==0)bad("Case does not belong to this customer.");}
    private void requireBillableAppointment(UUID appointmentId,UUID customerId){
        Map<String,Object> appointment=jdbc.query("SELECT customer_id,booking_type FROM auralife.appointments WHERE id=?",(rs,row)->Map.<String,Object>of("customerId",rs.getObject("customer_id",UUID.class),"type",rs.getString("booking_type")),appointmentId).stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"APPOINTMENT_NOT_FOUND","Booking was not found."));
        if(!customerId.equals(appointment.get("customerId")))bad("Booking does not belong to this customer.");
        if ("FREE_TRIAL".equals(appointment.get("type"))) {
            bad("Free trial bookings cannot be invoiced or paid.");
        }
        if ("THURSDAY_CAMP".equals(appointment.get("type"))) {
            bad("Thursday healing camp bookings cannot be invoiced through the standard billing workflow.");
        }
        Integer duplicate=jdbc.queryForObject("SELECT count(*) FROM auralife.invoices WHERE source_appointment_id=?",Integer.class,appointmentId);
        if(duplicate!=null&&duplicate>0)throw new ApiException(HttpStatus.CONFLICT,"BOOKING_ALREADY_INVOICED","This booking already has an invoice.");
    }
    private void requirePlan(UUID planId,UUID customerId){Integer n=jdbc.queryForObject("SELECT count(*) FROM auralife.healing_plans WHERE id=? AND customer_id=?",Integer.class,planId,customerId);if(n==null||n==0)bad("Package does not belong to this customer.");}
    private void audit(UUID actor,String action,String module,UUID id,Map<String,?> next){audit(actor,action,module,id,null,next);}
    private void audit(UUID actor,String action,String module,UUID id,Map<String,?> oldValue,Map<String,?> newValue){
        auditTrail.record(actor, action, module, id, oldValue, newValue, null, "SUCCESS",
            null, null, null);
    }
    private BigDecimal amount(BigDecimal value){return value==null?BigDecimal.ZERO.setScale(2):value.setScale(2,RoundingMode.HALF_UP);}
    private void bad(String message){throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_BILLING_OPERATION",message);}
    private void conflict(String message){throw new ApiException(HttpStatus.CONFLICT,"BILLING_CONFLICT",message);}
}
