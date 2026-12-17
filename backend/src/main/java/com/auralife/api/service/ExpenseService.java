package com.auralife.api.service;

import com.auralife.api.exception.ApiException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class ExpenseService {
    private static final List<String> CATEGORIES =
        List.of("OPERATING", "SOFTWARE_SUBSCRIPTION", "MARKETING", "COMMUNICATION", "HEALER_PAYOUT", "OTHER");
    private static final List<String> METHODS =
        List.of("CASH", "BANK_TRANSFER", "UPI", "CARD", "PAYMENT_GATEWAY", "MANUAL", "OTHER");
    private static final List<String> PAYMENT_STATUSES = List.of("PENDING", "PAID", "CANCELLED");

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RecordLifecycleService lifecycle;

    public ExpenseService(JdbcTemplate jdbc, ObjectMapper objectMapper,
        RecordLifecycleService lifecycle) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.lifecycle = lifecycle;
    }

    @Transactional
    public Map<String, Object> create(Map<String, Object> body, UUID actorId) {
        String category = text(body, "category");
        String description = text(body, "description");
        String method = text(body, "paymentMethod");
        String paymentStatus = text(body, "paymentStatus");
        BigDecimal amount = decimal(body, "amount");
        LocalDate expenseDate = date(body, "expenseDate");
        String documentReference = text(body, "documentReference");
        if (!CATEGORIES.contains(category) || !METHODS.contains(method)
            || !PAYMENT_STATUSES.contains(paymentStatus) || amount.signum() <= 0
            || description == null || description.length() > 1000) {
            throw bad("EXPENSE_INVALID", "The expense category, amount, payment method, or description is invalid.");
        }
        if ("PAID".equals(paymentStatus) && expenseDate.isAfter(LocalDate.now(com.auralife.api.time.IndiaTime.ZONE))) {
            throw bad("EXPENSE_DATE_INVALID", "A paid expense cannot have a future expense date.");
        }
        UUID id = jdbc.queryForObject("""
            INSERT INTO auralife.expenses(
              category,description,amount,currency,expense_date,payment_method,payment_status,
              paid_at,document_reference,requested_by)
            VALUES (?, ?, ?, 'INR', ?, ?, ?, CASE WHEN ?='PAID' THEN now() ELSE NULL END, ?, ?)
            RETURNING id
            """, UUID.class, category, description, amount, expenseDate, method, paymentStatus,
            paymentStatus, documentReference, actorId);
        audit(actorId, "EXPENSE_CREATED", "EXPENSE", id, null,
            Map.of("category", category, "amount", amount, "status", "PENDING_APPROVAL"));
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("category", category);
        snapshot.put("description", description);
        snapshot.put("amount", amount);
        snapshot.put("currency", "INR");
        snapshot.put("expenseDate", expenseDate);
        snapshot.put("paymentMethod", method);
        snapshot.put("paymentStatus", paymentStatus);
        snapshot.put("documentReference", documentReference);
        lifecycle.saveDraft("EXPENSE", id, actorId, snapshot, "Expense created.");
        lifecycle.submit("EXPENSE", id, actorId, snapshot, null);
        return detail(id);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(
        LocalDate from, LocalDate to, String category, String approvalStatus
    ) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (from != null) {
            where.append(" AND e.expense_date >= ? ");
            args.add(from);
        }
        if (to != null) {
            where.append(" AND e.expense_date <= ? ");
            args.add(to);
        }
        if (category != null && !category.isBlank()) {
            where.append(" AND e.category=? ");
            args.add(category);
        }
        if (approvalStatus != null && !approvalStatus.isBlank()) {
            where.append(" AND e.approval_status=? ");
            args.add(approvalStatus);
        }
        List<Map<String, Object>> rows = jdbc.query("""
            SELECT e.*,u.email AS requested_by_email,a.email AS approved_by_email
            FROM auralife.expenses e
              JOIN auralife.users u ON u.id=e.requested_by
              LEFT JOIN auralife.users a ON a.id=e.approved_by
            """ + where + " ORDER BY e.expense_date DESC,e.created_at DESC",
            (rs, row) -> expenseRow(rs), args.toArray()
        );
        for (Map<String, Object> row : rows) {
            row.put("approvalHistory", approvalHistory((UUID) row.get("id")));
        }
        return rows;
    }

    @Transactional
    public Map<String, Object> transition(UUID expenseId, String target, String reason, UUID actorId) {
        Map<String, Object> current = jdbc.query("""
            SELECT id,amount,approval_status FROM auralife.expenses WHERE id=? FOR UPDATE
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("amount", rs.getBigDecimal("amount"));
                item.put("status", rs.getString("approval_status"));
                return item;
            }, expenseId).stream().findFirst().orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "EXPENSE_NOT_FOUND", "Expense was not found."));
        String status = (String) current.get("status");
        if (!"PENDING_APPROVAL".equals(status) || !List.of("APPROVED", "REJECTED").contains(target)) {
            throw new ApiException(HttpStatus.CONFLICT, "EXPENSE_TRANSITION_INVALID",
                "The requested expense approval transition is not permitted.");
        }
        if (!StringUtils.hasText(reason)) {
            throw bad("EXPENSE_REASON_REQUIRED", "A reason is required for the expense decision.");
        }
        jdbc.update("""
            UPDATE auralife.expenses SET approval_status=?,approved_by=?,approved_at=now(),updated_at=now()
            WHERE id=?
            """, target, actorId, expenseId);
        jdbc.update("""
            INSERT INTO auralife.expense_approval_history(
              expense_id,from_status,to_status,actor_id,reason)
            VALUES (?, ?, ?, ?, ?)
            """, expenseId, status, target, actorId, reason.trim());
        UUID adjustmentId = jdbc.queryForObject("""
            INSERT INTO auralife.financial_adjustments(
              adjustment_type,source_record_id,amount,reason,actor_id)
            VALUES ('EXPENSE', ?, ?, ?, ?)
            RETURNING id
            """, UUID.class, expenseId, current.get("amount"), reason.trim(), actorId);
        lifecycle.createFinalized("FINANCIAL_ADJUSTMENT", adjustmentId,
            actorId, Map.of("adjustmentType", "EXPENSE", "sourceRecordId", expenseId,
                "amount", current.get("amount"), "reason", reason.trim()),
            "Expense approval adjustment recorded.");
        lifecycle.lock("EXPENSE", expenseId, actorId, reason.trim());
        audit(actorId, "EXPENSE_" + target, "EXPENSE", expenseId,
            Map.of("status", status), Map.of("status", target, "reason", reason.trim()));
        return detail(expenseId);
    }

    private Map<String, Object> detail(UUID expenseId) {
        Map<String, Object> item = jdbc.query("""
            SELECT e.*,u.email AS requested_by_email,a.email AS approved_by_email
            FROM auralife.expenses e
              JOIN auralife.users u ON u.id=e.requested_by
              LEFT JOIN auralife.users a ON a.id=e.approved_by
            WHERE e.id=?
            """,             (rs, row) -> expenseRow(rs), expenseId).stream().findFirst().orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "EXPENSE_NOT_FOUND", "Expense was not found."));
        item.put("approvalHistory", approvalHistory(expenseId));
        Map<String, Object> lifecycleDetail = lifecycle.detailIfExists("EXPENSE", expenseId);
        if (lifecycleDetail != null) item.put("lifecycle", lifecycleDetail);
        return item;
    }

    private Map<String, Object> expenseRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", rs.getObject("id", UUID.class));
        item.put("category", rs.getString("category"));
        item.put("description", rs.getString("description"));
        item.put("amount", rs.getBigDecimal("amount"));
        item.put("currency", rs.getString("currency").trim());
        item.put("expenseDate", rs.getObject("expense_date", LocalDate.class));
        item.put("paymentMethod", rs.getString("payment_method"));
        item.put("paymentStatus", rs.getString("payment_status"));
        item.put("paidAt", rs.getObject("paid_at", OffsetDateTime.class));
        item.put("documentReference", rs.getString("document_reference"));
        item.put("approvalStatus", rs.getString("approval_status"));
        item.put("requestedBy", rs.getObject("requested_by", UUID.class));
        item.put("requestedByEmail", rs.getString("requested_by_email"));
        item.put("approvedBy", rs.getObject("approved_by", UUID.class));
        item.put("approvedByEmail", rs.getString("approved_by_email"));
        item.put("approvedAt", rs.getObject("approved_at", OffsetDateTime.class));
        item.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
        item.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
        return item;
    }

    private List<Map<String, Object>> approvalHistory(UUID expenseId) {
        return jdbc.query("""
            SELECT h.from_status,h.to_status,h.reason,h.created_at,u.email AS actor_email
            FROM auralife.expense_approval_history h
              JOIN auralife.users u ON u.id=h.actor_id
            WHERE h.expense_id=? ORDER BY h.created_at
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("fromStatus", rs.getString("from_status"));
                item.put("toStatus", rs.getString("to_status"));
                item.put("reason", rs.getString("reason"));
                item.put("actorEmail", rs.getString("actor_email"));
                item.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                return item;
            }, expenseId);
    }

    private void audit(
        UUID actorId, String action, String module, UUID recordId,
        Map<String, ?> previous, Map<String, ?> next
    ) {
        jdbc.update("""
            INSERT INTO auralife.audit_logs(
              actor_user_id,actor_role,action,resource_type,resource_id,
              previous_value,new_value,operation_result,metadata)
            VALUES (?, 'ADMIN', ?, ?, ?, ?::jsonb, ?::jsonb, 'SUCCESS', '{}'::jsonb)
            """, actorId, action, module, recordId, json(previous), json(next));
    }

    private String json(Map<String, ?> value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Could not serialize the expense audit record.", ex);
        }
    }

    private String text(Map<String, Object> body, String key) {
        Object value = body.get(key);
        return value == null || !StringUtils.hasText(value.toString()) ? null : value.toString().trim();
    }

    private BigDecimal decimal(Map<String, Object> body, String key) {
        try {
            return new BigDecimal(String.valueOf(body.get(key)));
        } catch (RuntimeException ex) {
            throw bad("EXPENSE_AMOUNT_INVALID", "Enter a valid expense amount.");
        }
    }

    private LocalDate date(Map<String, Object> body, String key) {
        String value = text(body, key);
        if (value == null) {
            throw bad("EXPENSE_DATE_REQUIRED", "An expense date is required.");
        }
        try {
            return LocalDate.parse(value);
        } catch (RuntimeException ex) {
            throw bad("EXPENSE_DATE_INVALID", "The expense date is invalid.");
        }
    }

    private ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}
