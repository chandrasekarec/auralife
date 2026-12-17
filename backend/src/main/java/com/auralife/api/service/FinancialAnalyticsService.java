package com.auralife.api.service;

import com.auralife.api.exception.ApiException;
import com.auralife.api.time.IndiaTime;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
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
public class FinancialAnalyticsService {
    private static final List<String> FOLLOW_UP_STATUSES =
        List.of("NOT_CONTACTED", "CONTACTED", "PROMISE_TO_PAY", "DISPUTED", "RESOLVED");

    private final JdbcTemplate jdbc;

    public FinancialAnalyticsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(IndiaTime.ZONE);
        LocalDate start = from == null ? today.withDayOfMonth(1) : from;
        LocalDate end = to == null ? today : to;
        validateRange(start, end);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("currency", "INR");
        result.put("timezone", "Asia/Kolkata");
        result.put("range", Map.of("from", start, "to", end));
        Map<String, Object> summary = summary(start, end);
        summary.put("growthPercent", growthPercent(start, end));
        result.put("summary", summary);
        result.put("periods", periods(today, start, end));
        result.put("trends", trends(start, end, today));
        result.put("revenueByPackage", packageRevenue(start, end));
        result.put("revenueByServiceType", serviceTypeRevenue(start, end));
        result.put("revenueByCustomerType", customerTypeRevenue(start, end));
        result.put("paymentStatus", paymentStatusDistribution(start, end));
        result.put("outstanding", outstandingSummary(start, end));
        result.put("activePackages", activePackageSummary(start, end));
        result.put("refunds", refundAnalytics(start, end));
        result.put("expenses", expenseAnalytics(start, end));
        result.put("healerPayouts", healerPayoutAnalytics(start, end));
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now(IndiaTime.ZONE).withDayOfMonth(1) : from;
        LocalDate end = to == null ? LocalDate.now(IndiaTime.ZONE) : to;
        validateRange(start, end);
        OffsetDateTime startAt = start.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime endAt = end.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();

        Map<String, Object> row = jdbc.queryForMap("""
            WITH payment_totals AS (
              SELECT
                COALESCE(sum(CASE WHEN p.status IN ('PAID','REFUNDED') THEN p.amount ELSE 0 END),0) AS paid,
                COALESCE(sum(CASE WHEN p.status='PENDING' THEN p.amount ELSE 0 END),0) AS pending,
                count(*) FILTER (WHERE p.status='FAILED') AS failed_count,
                count(*) FILTER (WHERE p.status='CANCELLED') AS cancelled_count
              FROM auralife.payments p
              WHERE (p.paid_at >= ? AND p.paid_at < ? AND p.status IN ('PAID','REFUNDED'))
                 OR (p.created_at >= ? AND p.created_at < ? AND p.status IN ('PENDING','FAILED','CANCELLED'))
            ),
            refund_totals AS (
              SELECT COALESCE(sum(r.amount),0) AS refunds
              FROM auralife.refund_requests r
              WHERE r.status='COMPLETED' AND r.completed_at >= ? AND r.completed_at < ?
            ),
            invoice_totals AS (
              SELECT
                COALESCE(sum(GREATEST(i.total_amount -
                  COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                    WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                  + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                    WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0)),0) AS outstanding,
                COALESCE(sum(GREATEST(
                  COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                    WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                  - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                    WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0)),0) AS paid_invoice_amount,
                COALESCE(sum(CASE WHEN i.status='PARTIALLY_PAID' THEN GREATEST(
                  COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                    WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                  - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                    WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0) ELSE 0 END),0) AS partially_paid,
                COALESCE(sum(i.total_amount -
                  COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                    WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)),0) AS accrual_revenue,
                count(*) FILTER (WHERE i.status='OVERDUE'
                  OR (i.due_date < (now() AT TIME ZONE 'Asia/Kolkata')::date
                      AND i.status IN ('UNPAID','PARTIALLY_PAID'))) AS overdue_count,
                count(*) FILTER (WHERE i.status IN ('UNPAID','PARTIALLY_PAID')) AS pending_invoice_count
              FROM auralife.invoices i
              WHERE i.invoice_date BETWEEN ? AND ? AND i.status <> 'CANCELLED'
            ),
            expense_totals AS (
              SELECT
                COALESCE(sum(CASE WHEN e.approval_status='APPROVED' THEN e.amount ELSE 0 END),0) AS approved_expenses,
                COALESCE(sum(CASE WHEN e.payment_status='PAID' AND e.paid_at >= ? AND e.paid_at < ? THEN e.amount ELSE 0 END),0) AS paid_expenses
              FROM auralife.expenses e
              WHERE e.expense_date BETWEEN ? AND ?
            )
            SELECT pt.paid, rt.refunds, pt.pending, pt.failed_count, pt.cancelled_count,
              it.outstanding, it.paid_invoice_amount, it.partially_paid, it.accrual_revenue, it.overdue_count,
              it.pending_invoice_count, et.approved_expenses, et.paid_expenses
            FROM payment_totals pt CROSS JOIN refund_totals rt CROSS JOIN invoice_totals it
              CROSS JOIN expense_totals et
            """,
            startAt, endAt, startAt, endAt,
            startAt, endAt,
            start, end,
            startAt, endAt, start, end
        );

        BigDecimal paid = number(row, "paid");
        BigDecimal refunds = number(row, "refunds");
        BigDecimal collected = paid.subtract(refunds).max(BigDecimal.ZERO);
        BigDecimal approvedExpenses = number(row, "approved_expenses");
        BigDecimal paidExpenses = number(row, "paid_expenses");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalRevenue", collected);
        result.put("totalCollected", collected);
        result.put("recognizedRevenue", collected);
        result.put("outstandingPayments", number(row, "outstanding"));
        result.put("partiallyPaidAmount", number(row, "partially_paid"));
        result.put("pendingPayments", number(row, "pending"));
        result.put("totalRefunds", refunds);
        result.put("totalExpenses", approvedExpenses);
        result.put("netProfit", collected.subtract(approvedExpenses));
        result.put("netCashFlow", collected.subtract(paidExpenses));
        result.put("cashOutflows", paidExpenses);
        result.put("accrualRevenue", number(row, "accrual_revenue"));
        result.put("accrualExpenses", approvedExpenses);
        result.put("accrualProfit", number(row, "accrual_revenue").subtract(approvedExpenses));
        result.put("overdueCount", row.get("overdue_count"));
        result.put("pendingInvoiceCount", row.get("pending_invoice_count"));
        result.put("failedPaymentCount", row.get("failed_count"));
        result.put("cancelledPaymentCount", row.get("cancelled_count"));
        result.put("currency", "INR");
        result.put("timezone", "Asia/Kolkata");
        result.put("from", start);
        result.put("to", end);
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> transactions(
        LocalDate from, LocalDate to, String status, String method, String search, int limit
    ) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (from != null) {
            where.append(" AND COALESCE(p.paid_at,p.created_at) >= ? ");
            args.add(from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime());
        }
        if (to != null) {
            where.append(" AND COALESCE(p.paid_at,p.created_at) < ? ");
            args.add(to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND p.status=? ");
            args.add(status);
        }
        if (method != null && !method.isBlank()) {
            where.append(" AND p.payment_method=? ");
            args.add(method);
        }
        if (search != null && !search.isBlank()) {
            where.append("""
            AND (c.full_name ILIKE ? OR cast(p.customer_id AS text) ILIKE ?
              OR p.payment_reference ILIKE ? OR COALESCE(tx.transaction_reference,'') ILIKE ?
              OR COALESCE(i.invoice_number,'') ILIKE ?
              OR COALESCE(prog_t.title,pr.slug,'') ILIKE ?
              OR COALESCE(hp.session_type,'') ILIKE ?)
            """);
            String term = "%" + search.trim() + "%";
            args.add(term);
            args.add(term);
            args.add(term);
            args.add(term);
            args.add(term);
            args.add(term);
            args.add(term);
        }
        args.add(Math.min(500, Math.max(1, limit)));
        return jdbc.query("""
            SELECT p.id,p.customer_id,c.full_name AS customer_name,p.invoice_id,i.invoice_number,
              p.payment_reference,p.amount,p.currency,p.payment_method,p.status,
              COALESCE(p.paid_at,p.created_at) AS payment_date,
              COALESCE(p.appointment_id,i.source_appointment_id) AS appointment_id,
              a.booking_reference,COALESCE(p.healing_plan_id,i.healing_plan_id) AS package_id,
              hp.status AS package_status,pr.slug AS package_slug,prog_t.title AS package_name,
              tx.transaction_reference
            FROM auralife.payments p JOIN auralife.customers c ON c.id=p.customer_id
              LEFT JOIN auralife.invoices i ON i.id=p.invoice_id
              LEFT JOIN auralife.appointments a ON a.id=COALESCE(p.appointment_id,i.source_appointment_id)
              LEFT JOIN auralife.healing_plans hp ON hp.id=COALESCE(p.healing_plan_id,i.healing_plan_id)
              LEFT JOIN auralife.programs pr ON pr.id=hp.program_id
              LEFT JOIN auralife.program_translations prog_t ON prog_t.program_id=pr.id AND prog_t.locale='en'
              LEFT JOIN LATERAL (
                SELECT transaction_reference FROM auralife.payment_transactions
                WHERE payment_id=p.id ORDER BY recorded_at DESC LIMIT 1
              ) tx ON true
            """ + where + " ORDER BY COALESCE(p.paid_at,p.created_at) DESC,p.id DESC LIMIT ?",
            (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("transactionId", rs.getObject("id", UUID.class));
                item.put("customerId", rs.getObject("customer_id", UUID.class));
                item.put("customerName", rs.getString("customer_name"));
                item.put("invoiceId", rs.getObject("invoice_id", UUID.class));
                item.put("invoiceNumber", rs.getString("invoice_number"));
                item.put("bookingId", rs.getObject("appointment_id", UUID.class));
                item.put("bookingReference", rs.getString("booking_reference"));
                item.put("packageId", rs.getObject("package_id", UUID.class));
                item.put("packageName", rs.getString("package_name") == null
                    ? rs.getString("package_slug") : rs.getString("package_name"));
                item.put("packageStatus", rs.getString("package_status"));
                item.put("paymentDate", rs.getObject("payment_date", OffsetDateTime.class));
                item.put("paymentMethod", rs.getString("payment_method"));
                item.put("amount", rs.getBigDecimal("amount"));
                item.put("currency", rs.getString("currency").trim());
                item.put("status", rs.getString("status"));
                item.put("reference", rs.getString("payment_reference"));
                item.put("transactionReference", rs.getString("transaction_reference"));
                return item;
            }, args.toArray()
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> outstanding(
        LocalDate from, LocalDate to, UUID customerId, UUID packageId, String status
    ) {
        LocalDate start = from == null ? LocalDate.now(IndiaTime.ZONE).withDayOfMonth(1) : from;
        LocalDate end = to == null ? LocalDate.now(IndiaTime.ZONE) : to;
        validateRange(start, end);
        StringBuilder where = new StringBuilder(" WHERE i.status <> 'CANCELLED' ");
        List<Object> args = new ArrayList<>();
        where.append(" AND i.invoice_date >= ? AND i.invoice_date <= ? ");
        args.add(start);
        args.add(end);
        if (customerId != null) {
            where.append(" AND i.customer_id=? ");
            args.add(customerId);
        }
        if (packageId != null) {
            where.append(" AND i.healing_plan_id=? ");
            args.add(packageId);
        }
        if (status != null && !status.isBlank()) {
            if ("OVERDUE".equals(status)) {
                where.append("""
                    AND (i.status='OVERDUE' OR (i.due_date < (now() AT TIME ZONE 'Asia/Kolkata')::date
                      AND i.status IN ('UNPAID','PARTIALLY_PAID')))
                    """);
            } else {
                where.append(" AND i.status=? ");
                args.add(status);
            }
        }
        List<Map<String, Object>> rows = jdbc.query("""
            SELECT i.id,i.invoice_number,i.customer_id,c.full_name AS customer_name,i.healing_plan_id,
              i.invoice_date,i.due_date,i.total_amount,i.status,
              GREATEST(COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                  WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0) AS paid_amount,
              rf.follow_up_status,rf.next_follow_up_at,rf.notes
            FROM auralife.invoices i JOIN auralife.customers c ON c.id=i.customer_id
              LEFT JOIN auralife.receivable_followups rf ON rf.invoice_id=i.id
            """ + where + " ORDER BY i.due_date ASC NULLS LAST,i.invoice_date DESC",
            (rs, row) -> {
                BigDecimal total = rs.getBigDecimal("total_amount");
                BigDecimal paid = rs.getBigDecimal("paid_amount");
                LocalDate due = rs.getObject("due_date", LocalDate.class);
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("invoiceId", rs.getObject("id", UUID.class));
                item.put("invoiceNumber", rs.getString("invoice_number"));
                item.put("customerId", rs.getObject("customer_id", UUID.class));
                item.put("customerName", rs.getString("customer_name"));
                item.put("packageId", rs.getObject("healing_plan_id", UUID.class));
                item.put("invoiceDate", rs.getObject("invoice_date", LocalDate.class));
                item.put("dueDate", due);
                item.put("totalAmount", total);
                item.put("paidAmount", paid);
                item.put("outstandingAmount", total.subtract(paid).max(BigDecimal.ZERO));
                item.put("status", rs.getString("status"));
                item.put("overdueDays", due == null ? 0 :
                    Math.max(0, (int) java.time.temporal.ChronoUnit.DAYS.between(
                        due, LocalDate.now(IndiaTime.ZONE))));
                item.put("followUpStatus", rs.getString("follow_up_status") == null
                    ? "NOT_CONTACTED" : rs.getString("follow_up_status"));
                item.put("nextFollowUpAt", rs.getObject("next_follow_up_at", OffsetDateTime.class));
                item.put("notes", rs.getString("notes"));
                item.put("partialPaymentHistory", partialPayments(rs.getObject("id", UUID.class)));
                return item;
            }, args.toArray()
        );
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("rows", rows);
        result.put("customerBalances", customerBalances(start, end));
        result.put("summary", outstandingSummary(start, end));
        return result;
    }

    @Transactional
    public Map<String, Object> updateFollowUp(
        UUID invoiceId, String followUpStatus, OffsetDateTime nextFollowUpAt,
        String notes, UUID actorId
    ) {
        if (!FOLLOW_UP_STATUSES.contains(followUpStatus)) {
            throw bad("FOLLOW_UP_STATUS_INVALID", "The receivable follow-up status is invalid.");
        }
        Integer exists = jdbc.queryForObject(
            "SELECT count(*) FROM auralife.invoices WHERE id=?", Integer.class, invoiceId);
        if (exists == null || exists == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Invoice was not found.");
        }
        jdbc.update("""
            INSERT INTO auralife.receivable_followups(
              invoice_id,follow_up_status,next_follow_up_at,notes,updated_by)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT(invoice_id) DO UPDATE SET
              follow_up_status=EXCLUDED.follow_up_status,
              next_follow_up_at=EXCLUDED.next_follow_up_at,
              notes=EXCLUDED.notes,
              updated_by=EXCLUDED.updated_by,
              updated_at=now()
            """, invoiceId, followUpStatus, nextFollowUpAt, notes, actorId);
        jdbc.update("""
            INSERT INTO auralife.audit_logs(
              actor_user_id,actor_role,action,resource_type,resource_id,
              previous_value,new_value,operation_result,metadata)
            VALUES (?, 'ADMIN', 'RECEIVABLE_FOLLOW_UP_UPDATED', 'INVOICE', ?, NULL,
              ?::jsonb,'SUCCESS','{}'::jsonb)
            """, actorId, invoiceId, "{\"followUpStatus\":\"" + followUpStatus + "\"}");
        return Map.of("invoiceId", invoiceId, "followUpStatus", followUpStatus);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> activePackages(LocalDate from, LocalDate to) {
        StringBuilder where = new StringBuilder(" WHERE hp.status IN ('ACTIVE','PENDING_PAYMENT') ");
        List<Object> args = new ArrayList<>();
        if (from != null) {
            where.append(" AND hp.created_at >= ? ");
            args.add(from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime());
        }
        if (to != null) {
            where.append(" AND hp.created_at < ? ");
            args.add(to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime());
        }
        return jdbc.query("""
            SELECT hp.id,hp.customer_id,c.full_name AS customer_name,hp.status,hp.starts_on,hp.ends_on,
              hp.package_total,hp.session_type,pr.slug AS package_slug,pt.title AS package_name,
              COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                WHERE p.healing_plan_id=hp.id AND p.status IN ('PAID','REFUNDED')),0)
                - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                  JOIN auralife.payments p ON p.id=r.payment_id
                  WHERE p.healing_plan_id=hp.id AND r.status='COMPLETED'),0) AS amount_collected,
              (SELECT count(*) FROM auralife.healing_plan_sessions hps WHERE hps.plan_id=hp.id) AS sessions_included,
              (SELECT count(*) FROM auralife.healing_plan_sessions hps
                WHERE hps.plan_id=hp.id AND hps.status='COMPLETED') AS sessions_completed,
              (SELECT count(*) FROM auralife.healing_plan_sessions hps
                WHERE hps.plan_id=hp.id AND hps.status IN ('PENDING','SCHEDULED','RESCHEDULED')) AS remaining_sessions
            FROM auralife.healing_plans hp JOIN auralife.customers c ON c.id=hp.customer_id
              LEFT JOIN auralife.programs pr ON pr.id=hp.program_id
              LEFT JOIN auralife.program_translations pt ON pt.program_id=pr.id AND pt.locale='en'
            """ + where + " ORDER BY hp.created_at DESC",
            (rs, row) -> {
                BigDecimal purchase = rs.getBigDecimal("package_total") == null
                    ? BigDecimal.ZERO : rs.getBigDecimal("package_total");
                BigDecimal collected = rs.getBigDecimal("amount_collected");
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("packageId", rs.getObject("id", UUID.class));
                item.put("customerId", rs.getObject("customer_id", UUID.class));
                item.put("customerName", rs.getString("customer_name"));
                item.put("packageName", rs.getString("package_name") == null
                    ? rs.getString("package_slug") : rs.getString("package_name"));
                item.put("status", rs.getString("status"));
                item.put("sessionType", rs.getString("session_type"));
                item.put("purchaseAmount", purchase);
                item.put("amountCollected", collected);
                item.put("outstandingBalance", purchase.subtract(collected).max(BigDecimal.ZERO));
                item.put("sessionsIncluded", rs.getLong("sessions_included"));
                item.put("sessionsCompleted", rs.getLong("sessions_completed"));
                item.put("remainingSessions", rs.getLong("remaining_sessions"));
                item.put("startsOn", rs.getObject("starts_on", LocalDate.class));
                item.put("expiryDate", rs.getObject("ends_on", LocalDate.class));
                item.put("renewalAmount", purchase);
                return item;
            }, args.toArray()
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> refundAnalytics(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now(IndiaTime.ZONE).withDayOfMonth(1) : from;
        LocalDate end = to == null ? LocalDate.now(IndiaTime.ZONE) : to;
        OffsetDateTime startAt = start.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime endAt = end.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        Map<String, Object> summary = jdbc.queryForMap("""
            SELECT
              count(*) AS requests,
              count(*) FILTER (WHERE status='PENDING_APPROVAL') AS pending,
              count(*) FILTER (WHERE status='PROCESSING') AS approved,
              count(*) FILTER (WHERE status='COMPLETED') AS completed,
              count(*) FILTER (WHERE status='REJECTED') AS rejected,
              COALESCE(sum(amount) FILTER (WHERE status='COMPLETED'),0) AS total_refunds
            FROM auralife.refund_requests
            WHERE requested_at >= ? AND requested_at < ?
            """, startAt, endAt);
        List<Map<String, Object>> requests = jdbc.query("""
            SELECT r.id,r.payment_id,r.invoice_id,r.amount,r.reason,r.refund_method,r.status,
              r.refund_reference,r.requested_at,r.completed_at,c.full_name AS customer_name,
              i.invoice_number,p.payment_reference
            FROM auralife.refund_requests r JOIN auralife.payments p ON p.id=r.payment_id
              JOIN auralife.customers c ON c.id=p.customer_id
              LEFT JOIN auralife.invoices i ON i.id=r.invoice_id
            WHERE r.requested_at >= ? AND r.requested_at < ?
            ORDER BY r.requested_at DESC
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("paymentId", rs.getObject("payment_id", UUID.class));
                item.put("invoiceId", rs.getObject("invoice_id", UUID.class));
                item.put("customerName", rs.getString("customer_name"));
                item.put("invoiceNumber", rs.getString("invoice_number"));
                item.put("paymentReference", rs.getString("payment_reference"));
                item.put("amount", rs.getBigDecimal("amount"));
                item.put("reason", rs.getString("reason"));
                item.put("method", rs.getString("refund_method"));
                item.put("status", rs.getString("status"));
                item.put("refundReference", rs.getString("refund_reference"));
                item.put("requestedAt", rs.getObject("requested_at", OffsetDateTime.class));
                item.put("completedAt", rs.getObject("completed_at", OffsetDateTime.class));
                item.put("history", refundHistory(rs.getObject("id", UUID.class)));
                return item;
            }, startAt, endAt);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("requests", summary.get("requests"));
        result.put("pending", summary.get("pending"));
        result.put("approved", summary.get("approved"));
        result.put("completed", summary.get("completed"));
        result.put("rejected", summary.get("rejected"));
        result.put("totalRefunds", number(summary, "total_refunds"));
        result.put("items", requests);
        return result;
    }

    private Map<String, Object> outstandingSummary(LocalDate from, LocalDate to) {
        OffsetDateTime startAt = from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime endAt = to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        Map<String, Object> row = jdbc.queryForMap("""
            SELECT
              COALESCE(sum(GREATEST(i.total_amount -
                COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                  WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                  WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0)),0) AS outstanding,
              count(*) FILTER (WHERE i.due_date < (now() AT TIME ZONE 'Asia/Kolkata')::date
                AND i.status IN ('UNPAID','PARTIALLY_PAID')) AS overdue_count,
              count(*) FILTER (WHERE i.status='PARTIALLY_PAID') AS partial_count
            FROM auralife.invoices i
            WHERE i.invoice_date BETWEEN ? AND ? AND i.status <> 'CANCELLED'
            """, from, to);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("outstanding", number(row, "outstanding"));
        result.put("overdueCount", row.get("overdue_count"));
        result.put("partialCount", row.get("partial_count"));
        result.put("from", from);
        result.put("to", to);
        result.put("startAt", startAt);
        result.put("endAt", endAt);
        return result;
    }

    private Map<String, Object> activePackageSummary(LocalDate from, LocalDate to) {
        Map<String, Object> row = jdbc.queryForMap("""
            SELECT count(*) AS active_count,
              COALESCE(sum(hp.package_total),0) AS purchase_amount,
              COALESCE(sum(GREATEST(COALESCE(hp.package_total,0)
                - COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                  WHERE p.healing_plan_id=hp.id AND p.status IN ('PAID','REFUNDED')),0)
                + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                  JOIN auralife.payments p ON p.id=r.payment_id
                  WHERE p.healing_plan_id=hp.id AND r.status='COMPLETED'),0),0)),0) AS outstanding_balance
            FROM auralife.healing_plans hp
            WHERE hp.status IN ('ACTIVE','PENDING_PAYMENT')
              AND hp.created_at >= ? AND hp.created_at < ?
            """, from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime(),
            to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("activeCount", row.get("active_count"));
        result.put("purchaseAmount", number(row, "purchase_amount"));
        result.put("outstandingBalance", number(row, "outstanding_balance"));
        return result;
    }

    private Map<String, Object> expenseAnalytics(LocalDate from, LocalDate to) {
        Map<String, Object> row = jdbc.queryForMap("""
            SELECT
              COALESCE(sum(amount) FILTER (WHERE approval_status='APPROVED'),0) AS approved,
              COALESCE(sum(amount) FILTER (WHERE payment_status='PAID'),0) AS paid,
              count(*) AS total_count
            FROM auralife.expenses
            WHERE expense_date BETWEEN ? AND ?
            """, from, to);
        List<Map<String, Object>> categories = jdbc.query("""
            SELECT category,COALESCE(sum(amount),0) AS amount,count(*) AS count
            FROM auralife.expenses
            WHERE expense_date BETWEEN ? AND ? AND approval_status='APPROVED'
            GROUP BY category ORDER BY amount DESC
            """, (rs, index) -> Map.of(
                "category", rs.getString("category"),
                "amount", rs.getBigDecimal("amount"),
                "count", rs.getLong("count")
            ), from, to);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("approved", number(row, "approved"));
        result.put("paid", number(row, "paid"));
        result.put("totalCount", row.get("total_count"));
        result.put("categories", categories);
        return result;
    }

    private Map<String, Object> healerPayoutAnalytics(LocalDate from, LocalDate to) {
        Map<String, Object> row = jdbc.queryForMap("""
            SELECT
              COALESCE(sum(net_amount) FILTER (WHERE status IN ('DRAFT','PENDING_APPROVAL','APPROVED','PROCESSING')),0) AS pending,
              COALESCE(sum(net_amount) FILTER (WHERE status='PAID'),0) AS paid,
              COALESCE(sum(gross_amount),0) AS applicable
            FROM auralife.healer_payouts
            WHERE period_start <= ? AND period_end >= ?
            """, to, from);
        List<Map<String, Object>> healers = jdbc.query("""
            SELECT h.id,h.display_name,
              (SELECT count(*) FROM auralife.appointments a
                JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
                WHERE a.healer_id=h.id
                  AND (coalesce(ts.actual_end_at,a.scheduled_start_at) AT TIME ZONE 'Asia/Kolkata')::date BETWEEN ? AND ?) AS assigned_sessions,
              (SELECT count(*) FROM auralife.appointments a
                JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
                WHERE a.healer_id=h.id AND ts.status='COMPLETED'
                  AND (coalesce(ts.actual_end_at,a.scheduled_start_at) AT TIME ZONE 'Asia/Kolkata')::date BETWEEN ? AND ?) AS completed_sessions,
              COALESCE((SELECT sum(p.net_amount) FROM auralife.healer_payouts p
                WHERE p.healer_id=h.id AND p.status IN ('DRAFT','PENDING_APPROVAL','APPROVED','PROCESSING')
                  AND p.period_start <= ? AND p.period_end >= ?),0) AS pending_payout,
              COALESCE((SELECT sum(p.net_amount) FROM auralife.healer_payouts p
                WHERE p.healer_id=h.id AND p.status='PAID'
                  AND p.period_start <= ? AND p.period_end >= ?),0) AS paid_payout
            FROM auralife.healers h ORDER BY h.display_name
            """, (rs, index) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("healerId", rs.getObject("id", UUID.class));
                item.put("healerName", rs.getString("display_name"));
                item.put("assignedSessions", rs.getLong("assigned_sessions"));
                item.put("completedSessions", rs.getLong("completed_sessions"));
                item.put("pendingPayout", rs.getBigDecimal("pending_payout"));
                item.put("paidPayout", rs.getBigDecimal("paid_payout"));
                return item;
            }, from, to, from, to, to, from, to, from);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("applicablePayout", number(row, "applicable"));
        result.put("pendingPayout", number(row, "pending"));
        result.put("paidPayout", number(row, "paid"));
        result.put("healers", healers);
        return result;
    }

    private Map<String, Object> periods(LocalDate today, LocalDate customFrom, LocalDate customTo) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("today", summary(today, today));
        result.put("thisWeek", summary(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), today));
        result.put("thisMonth", summary(today.withDayOfMonth(1), today));
        result.put("thisQuarter", summary(
            today.withMonth(((today.getMonthValue() - 1) / 3) * 3 + 1).withDayOfMonth(1), today));
        result.put("thisYear", summary(today.withDayOfYear(1), today));
        result.put("customRange", summary(customFrom, customTo));
        return result;
    }

    private BigDecimal growthPercent(LocalDate start, LocalDate end) {
        long days = java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1;
        LocalDate previousEnd = start.minusDays(1);
        LocalDate previousStart = previousEnd.minusDays(days - 1);
        BigDecimal current = (BigDecimal) summary(start, end).get("recognizedRevenue");
        BigDecimal previous = (BigDecimal) summary(previousStart, previousEnd).get("recognizedRevenue");
        if (previous.signum() == 0) {
            return null;
        }
        return current.subtract(previous).multiply(BigDecimal.valueOf(100))
            .divide(previous, 2, RoundingMode.HALF_UP);
    }

    private Map<String, Object> trends(LocalDate start, LocalDate end, LocalDate today) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("daily", trend("DAY", start, end));
        result.put("weekly", trend("WEEK", today.minusWeeks(11).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), today));
        result.put("monthly", trend("MONTH", today.minusMonths(11).withDayOfMonth(1), today));
        result.put("yearly", trend("YEAR", today.minusYears(4).withDayOfYear(1), today));
        return result;
    }

    private List<Map<String, Object>> trend(String bucket, LocalDate start, LocalDate end) {
        String trunc = switch (bucket) {
            case "DAY" -> "day";
            case "WEEK" -> "week";
            case "MONTH" -> "month";
            case "YEAR" -> "year";
            default -> throw new IllegalArgumentException("Unsupported trend bucket.");
        };
        OffsetDateTime startAt = start.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime endAt = end.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        String sql = """
            WITH events AS (
              SELECT date_trunc('%s', p.paid_at AT TIME ZONE 'Asia/Kolkata')::date AS period,
                'REVENUE' AS kind,p.amount
              FROM auralife.payments p
              WHERE p.status IN ('PAID','REFUNDED') AND p.paid_at >= ? AND p.paid_at < ?
              UNION ALL
              SELECT date_trunc('%s', r.completed_at AT TIME ZONE 'Asia/Kolkata')::date,
                'REFUND',r.amount
              FROM auralife.refund_requests r
              WHERE r.status='COMPLETED' AND r.completed_at >= ? AND r.completed_at < ?
              UNION ALL
              SELECT date_trunc('%s', e.paid_at AT TIME ZONE 'Asia/Kolkata')::date,
                'EXPENSE',e.amount
              FROM auralife.expenses e
              WHERE e.payment_status='PAID' AND e.paid_at >= ? AND e.paid_at < ?
            )
            SELECT period,kind,sum(amount) AS amount FROM events GROUP BY period,kind
            """.formatted(trunc, trunc, trunc);
        List<Map<String, Object>> rows = jdbc.query(sql, (rs, row) -> Map.of(
                "period", rs.getObject("period", LocalDate.class),
                "kind", rs.getString("kind"),
                "amount", rs.getBigDecimal("amount")
            ), startAt, endAt, startAt, endAt, startAt, endAt);
        Map<LocalDate, Map<String, BigDecimal>> values = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            LocalDate period = (LocalDate) row.get("period");
            Object kindValue = row.get("kind");
            Object amountValue = row.get("amount");
            if (!(kindValue instanceof String kind) || !(amountValue instanceof BigDecimal amount)) continue;
            values.computeIfAbsent(period, ignored -> new LinkedHashMap<>())
                .merge(kind, amount, (first, second) ->
                    first == null ? second : (second == null ? first : first.add(second)));
        }
        List<Map<String, Object>> result = new ArrayList<>();
        LocalDate cursor = start;
        while (!cursor.isAfter(end)) {
            Map<String, BigDecimal> value = values.getOrDefault(cursor, Map.of());
            BigDecimal revenue = value.getOrDefault("REVENUE", BigDecimal.ZERO);
            BigDecimal refunds = value.getOrDefault("REFUND", BigDecimal.ZERO);
            BigDecimal expenses = value.getOrDefault("EXPENSE", BigDecimal.ZERO);
            BigDecimal netRevenue = revenue.subtract(refunds);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("period", cursor);
            item.put("revenue", revenue);
            item.put("refunds", refunds);
            item.put("expenses", expenses);
            item.put("netRevenue", netRevenue);
            item.put("profit", netRevenue.subtract(expenses));
            result.add(item);
            cursor = switch (bucket) {
                case "DAY" -> cursor.plusDays(1);
                case "WEEK" -> cursor.plusWeeks(1);
                case "MONTH" -> cursor.plusMonths(1);
                case "YEAR" -> cursor.plusYears(1);
                default -> cursor.plusDays(1);
            };
        }
        return result;
    }

    private List<Map<String, Object>> packageRevenue(LocalDate from, LocalDate to) {
        OffsetDateTime startAt = from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime endAt = to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        return jdbc.query("""
            SELECT hp.id,COALESCE(pt.title,pr.slug,'Healing package') AS package_name,
              COALESCE(sum(p.amount),0)-COALESCE(sum(r.amount),0) AS revenue
            FROM auralife.payments p JOIN auralife.healing_plans hp ON hp.id=p.healing_plan_id
              LEFT JOIN auralife.programs pr ON pr.id=hp.program_id
              LEFT JOIN auralife.program_translations pt ON pt.program_id=pr.id AND pt.locale='en'
              LEFT JOIN auralife.refund_requests r ON r.payment_id=p.id AND r.status='COMPLETED'
                AND r.completed_at >= ? AND r.completed_at < ?
            WHERE p.status IN ('PAID','REFUNDED') AND p.paid_at >= ? AND p.paid_at < ?
            GROUP BY hp.id,package_name ORDER BY revenue DESC
            """, (rs, row) -> Map.of(
                "packageId", rs.getObject("id", UUID.class),
                "packageName", rs.getString("package_name"),
                "revenue", rs.getBigDecimal("revenue")
            ), startAt, endAt, startAt, endAt);
    }

    private List<Map<String, Object>> serviceTypeRevenue(LocalDate from, LocalDate to) {
        OffsetDateTime startAt = from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime endAt = to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        return jdbc.query("""
            SELECT COALESCE(hp.session_type,ihp.session_type,a.session_type,'OTHER') AS service_type,
              COALESCE(sum(p.amount),0)-COALESCE(sum(r.amount),0) AS revenue
            FROM auralife.payments p
              LEFT JOIN auralife.healing_plans hp ON hp.id=p.healing_plan_id
              LEFT JOIN auralife.invoices i ON i.id=p.invoice_id
              LEFT JOIN auralife.healing_plans ihp ON ihp.id=i.healing_plan_id
              LEFT JOIN auralife.appointments a ON a.id=COALESCE(p.appointment_id,i.source_appointment_id)
              LEFT JOIN auralife.refund_requests r ON r.payment_id=p.id AND r.status='COMPLETED'
                AND r.completed_at >= ? AND r.completed_at < ?
            WHERE p.status IN ('PAID','REFUNDED') AND p.paid_at >= ? AND p.paid_at < ?
            GROUP BY service_type ORDER BY revenue DESC
            """, (rs, row) -> Map.of(
                "serviceType", rs.getString("service_type"),
                "revenue", rs.getBigDecimal("revenue")
            ), startAt, endAt, startAt, endAt);
    }

    private List<Map<String, Object>> customerTypeRevenue(LocalDate from, LocalDate to) {
        OffsetDateTime startAt = from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime endAt = to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        return jdbc.query("""
            WITH first_payment AS (
              SELECT customer_id,min(paid_at) AS first_paid_at
              FROM auralife.payments
              WHERE status IN ('PAID','REFUNDED') AND paid_at IS NOT NULL
              GROUP BY customer_id
            ), current_payments AS (
              SELECT p.customer_id,p.amount,
                COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                  WHERE r.payment_id=p.id AND r.status='COMPLETED'
                    AND r.completed_at >= ? AND r.completed_at < ?),0) AS refunded
              FROM auralife.payments p
              WHERE p.status IN ('PAID','REFUNDED') AND p.paid_at >= ? AND p.paid_at < ?
            )
            SELECT CASE WHEN fp.first_paid_at >= ? THEN 'NEW' ELSE 'EXISTING' END AS customer_type,
              sum(cp.amount-cp.refunded) AS revenue
            FROM current_payments cp JOIN first_payment fp ON fp.customer_id=cp.customer_id
            GROUP BY customer_type ORDER BY customer_type
            """, (rs, row) -> Map.of(
                "customerType", rs.getString("customer_type"),
                "revenue", rs.getBigDecimal("revenue")
            ), startAt, endAt, startAt, endAt, startAt);
    }

    private List<Map<String, Object>> paymentStatusDistribution(LocalDate from, LocalDate to) {
        OffsetDateTime startAt = from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime endAt = to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        List<Map<String, Object>> rows = jdbc.query("""
            SELECT status,count(*) AS count,COALESCE(sum(amount),0) AS amount
            FROM auralife.payments
            WHERE created_at >= ? AND created_at < ?
            GROUP BY status
            """, (rs, row) -> Map.of(
                "status", rs.getString("status"),
                "count", rs.getLong("count"),
                "amount", rs.getBigDecimal("amount")
            ), startAt, endAt);
        Map<String, Object> overdue = jdbc.queryForMap("""
            SELECT count(*) AS count,COALESCE(sum(GREATEST(i.total_amount -
              COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
              + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0)),0) AS amount
            FROM auralife.invoices i
            WHERE i.due_date < (now() AT TIME ZONE 'Asia/Kolkata')::date
              AND i.status IN ('UNPAID','PARTIALLY_PAID')
              AND i.invoice_date BETWEEN ? AND ?
            """, from, to);
        rows.add(Map.of("status", "OVERDUE", "count", overdue.get("count"), "amount", number(overdue, "amount")));
        return rows;
    }

    private List<Map<String, Object>> partialPayments(UUID invoiceId) {
        return jdbc.query("""
            SELECT p.id,p.amount,p.currency,p.payment_method,p.status,p.payment_reference,p.paid_at,
              COALESCE(pt.transaction_reference,'') AS transaction_reference
            FROM auralife.payments p
              LEFT JOIN LATERAL (
                SELECT transaction_reference FROM auralife.payment_transactions
                WHERE payment_id=p.id ORDER BY recorded_at DESC LIMIT 1
              ) pt ON true
            WHERE p.invoice_id=? AND p.status IN ('PAID','REFUNDED','PENDING')
            ORDER BY COALESCE(p.paid_at,p.created_at)
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("paymentId", rs.getObject("id", UUID.class));
                item.put("amount", rs.getBigDecimal("amount"));
                item.put("currency", rs.getString("currency").trim());
                item.put("method", rs.getString("payment_method"));
                item.put("status", rs.getString("status"));
                item.put("reference", rs.getString("payment_reference"));
                item.put("transactionReference", rs.getString("transaction_reference"));
                item.put("paidAt", rs.getObject("paid_at", OffsetDateTime.class));
                return item;
            }, invoiceId);
    }

    private List<Map<String, Object>> customerBalances(LocalDate from, LocalDate to) {
        return jdbc.query("""
            SELECT i.customer_id,c.full_name,
              COALESCE(sum(GREATEST(i.total_amount -
                COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                  WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                  WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0)),0) AS outstanding
            FROM auralife.invoices i JOIN auralife.customers c ON c.id=i.customer_id
            WHERE i.status <> 'CANCELLED' AND i.invoice_date BETWEEN ? AND ?
            GROUP BY i.customer_id,c.full_name HAVING sum(GREATEST(i.total_amount -
              COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
              + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0))>0
            ORDER BY outstanding DESC
            """, (rs, row) -> Map.of(
                "customerId", rs.getObject("customer_id", UUID.class),
                "customerName", rs.getString("full_name"),
                "outstanding", rs.getBigDecimal("outstanding")
            ), from, to);
    }

    private List<Map<String, Object>> refundHistory(UUID refundId) {
        return jdbc.query("""
            SELECT action,previous_value,new_value,operation_result,created_at
            FROM auralife.audit_logs
            WHERE resource_type='REFUND' AND resource_id=? AND action LIKE 'REFUND_%'
            ORDER BY created_at
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("action", rs.getString("action"));
                item.put("previousValue", rs.getString("previous_value"));
                item.put("newValue", rs.getString("new_value"));
                item.put("result", rs.getString("operation_result"));
                item.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                return item;
            }, refundId);
    }

    private void validateRange(LocalDate start, LocalDate end) {
        if (end.isBefore(start)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE",
                "The financial report end date cannot precede its start date.");
        }
    }

    private ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    private BigDecimal number(Map<String, Object> row, String key) {
        Object value = row.get(key);
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return ((BigDecimal) value).setScale(2, RoundingMode.HALF_UP);
    }
}
