package com.auralife.api.service;

import com.auralife.api.dto.MaintenancePackageAssignRequest;
import com.auralife.api.dto.MaintenancePackageConfigRequest;
import com.auralife.api.dto.MaintenancePackageExtensionRequest;
import com.auralife.api.dto.MaintenancePackageStatusRequest;
import com.auralife.api.exception.ApiException;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MaintenancePackageService {
    private static final Set<String> PACKAGE_TYPES =
        Set.of("4_SESSION", "3_SESSION", "2_SESSION", "CUSTOM");
    private final JdbcTemplate jdbc;
    private final BillingService billing;
    private final AuditTrailService audit;

    public MaintenancePackageService(JdbcTemplate jdbc, BillingService billing, AuditTrailService audit) {
        this.jdbc = jdbc;
        this.billing = billing;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard(UUID customerId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("summary", jdbc.queryForMap("""
            SELECT
              count(*) AS total_packages,
              count(*) FILTER (WHERE status='ACTIVE' AND
                (expiry_date IS NULL OR expiry_date >= current_date)
                AND (activation_date IS NULL OR activation_date <= current_date)
                AND used_sessions < entitlement_sessions) AS active_packages,
              count(*) FILTER (WHERE status='PENDING_PAYMENT') AS pending_activation,
              COALESCE(sum(entitlement_sessions) FILTER
                (WHERE status NOT IN ('CANCELLED','REFUNDED')),0) AS sessions_purchased,
              COALESCE(sum(used_sessions),0) AS sessions_used,
              COALESCE(sum(GREATEST(entitlement_sessions-used_sessions,0))
                FILTER (WHERE status='ACTIVE'
                  AND (expiry_date IS NULL OR expiry_date >= current_date)
                  AND (activation_date IS NULL OR activation_date <= current_date)
                  AND used_sessions < entitlement_sessions),0) AS sessions_remaining,
              count(*) FILTER (WHERE status='ACTIVE' AND expiry_date BETWEEN current_date
                AND current_date + 30
                AND (activation_date IS NULL OR activation_date <= current_date)
                AND used_sessions < entitlement_sessions) AS expiring_soon,
              count(*) FILTER (WHERE status='FULLY_UTILIZED'
                OR used_sessions >= entitlement_sessions) AS completed_packages
            FROM auralife.maintenance_packages
            WHERE (?::uuid IS NULL OR customer_id = ?::uuid)
            """, customerId, customerId));
        result.put("packages", packageRows(null, null, customerId));
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> packageRows(String search, String status, UUID customerId) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            where.append("""
                 AND (mp.status=? OR (?='EXPIRED' AND mp.status='ACTIVE'
                   AND mp.expiry_date < current_date) OR (?='FULLY_UTILIZED'
                   AND mp.status='ACTIVE' AND mp.used_sessions >= mp.entitlement_sessions))
                """);
            args.add(status);
            args.add(status);
            args.add(status);
        }
        if (search != null && !search.isBlank()) {
            where.append("""
                 AND (mp.package_reference ILIKE ? OR mp.package_name ILIKE ?
                   OR c.full_name ILIKE ? OR c.phone_e164 ILIKE ? OR ce.case_ref ILIKE ?)
                """);
            String term = "%" + search.trim() + "%";
            for (int i = 0; i < 5; i++) args.add(term);
        }
        where.append(" AND (?::uuid IS NULL OR mp.customer_id = ?::uuid) ");
        args.add(customerId);
        args.add(customerId);
        return jdbc.query("""
            SELECT mp.id,mp.package_reference,mp.package_name,mp.package_type,mp.created_at,
              mp.entitlement_sessions,mp.used_sessions,mp.status,mp.activation_date,
              mp.expiry_date,mp.final_amount,mp.invoice_id,c.id AS customer_id,
              c.full_name AS customer_name,ce.id AS case_episode_id,ce.case_ref,
              COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                JOIN auralife.invoices i ON i.id=p.invoice_id
                WHERE i.id=mp.invoice_id AND p.status IN ('PAID','REFUNDED')),0)
                - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                WHERE r.invoice_id=mp.invoice_id AND r.status='COMPLETED'),0) AS amount_paid
            FROM auralife.maintenance_packages mp
            JOIN auralife.customers c ON c.id=mp.customer_id
            JOIN auralife.case_episodes ce ON ce.id=mp.case_episode_id
            """ + where + """
            ORDER BY CASE mp.status WHEN 'ACTIVE' THEN 0 WHEN 'PENDING_PAYMENT' THEN 1 ELSE 2 END,
              mp.expiry_date NULLS LAST,mp.created_at DESC
            """, this::packageListItem, args.toArray());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> eligibleCases(UUID customerId) {
        return jdbc.query("""
            SELECT ce.id AS case_episode_id,ce.case_ref,ce.title,ce.status,ce.customer_id,
              c.full_name AS customer_name,c.phone_e164,
              (SELECT count(*) FROM auralife.therapy_sessions ts
                WHERE ts.case_episode_id=ce.id AND ts.status='COMPLETED') AS completed_sessions,
              (SELECT count(*) FROM auralife.maintenance_packages mp
                WHERE mp.case_episode_id=ce.id AND mp.status IN
                  ('PENDING_PAYMENT','ACTIVE','ON_HOLD','REFUND_PENDING')) AS existing_packages
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id=ce.customer_id
            WHERE (?::uuid IS NULL OR ce.customer_id = ?::uuid)
            ORDER BY ce.updated_at DESC,c.full_name
            LIMIT 500
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                item.put("caseRef", rs.getString("case_ref"));
                item.put("caseName", rs.getString("title"));
                item.put("caseStatus", rs.getString("status"));
                item.put("customerId", rs.getObject("customer_id", UUID.class));
                item.put("customerName", rs.getString("customer_name"));
                item.put("phone", rs.getString("phone_e164"));
                item.put("completedSessions", rs.getLong("completed_sessions"));
                item.put("existingPackages", rs.getLong("existing_packages"));
                return item;
            }, customerId, customerId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> configuration() {
        return jdbc.query("""
            SELECT package_type,package_name,sequence_position,entitlement_sessions,
              validity_days,active
            FROM auralife.maintenance_package_sequence
            ORDER BY sequence_position
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("packageType", rs.getString("package_type"));
                item.put("packageName", rs.getString("package_name"));
                item.put("sequencePosition", rs.getInt("sequence_position"));
                item.put("sessionCount", rs.getInt("entitlement_sessions"));
                item.put("validityDays", rs.getInt("validity_days"));
                item.put("active", rs.getBoolean("active"));
                return item;
            });
    }

    @Transactional
    public List<Map<String, Object>> updateConfiguration(
        MaintenancePackageConfigRequest request, UUID actorId
    ) {
        Set<String> received = request.packageTypes().stream()
            .map(type -> type == null ? "" : type.packageType())
            .collect(java.util.stream.Collectors.toSet());
        if (received.size() != request.packageTypes().size() || !received.equals(PACKAGE_TYPES)) {
            throw bad("Configure each of the 4-session, 3-session, 2-session and custom types exactly once.");
        }
        Set<Integer> positions = request.packageTypes().stream()
            .map(type -> type == null ? -1 : type.sequencePosition())
            .collect(java.util.stream.Collectors.toSet());
        if (positions.size() != request.packageTypes().size()) {
            throw bad("Each maintenance package type must have a unique sequence position.");
        }
        int existingMax = jdbc.queryForObject(
            "SELECT COALESCE(max(sequence_position),0) FROM auralife.maintenance_package_sequence",
            Integer.class);
        int requestedMax = request.packageTypes().stream()
            .mapToInt(type -> type == null ? 0 : type.sequencePosition()).max().orElse(0);
        jdbc.update("""
            UPDATE auralife.maintenance_package_sequence
            SET sequence_position=sequence_position+?
            """, existingMax + requestedMax + 1);
        for (MaintenancePackageConfigRequest.PackageType type : request.packageTypes()) {
            jdbc.update("""
                UPDATE auralife.maintenance_package_sequence
                SET package_name=?,sequence_position=?,entitlement_sessions=?,validity_days=?,
                  active=?
                WHERE package_type=?
                """, type.packageName().trim(), type.sequencePosition(), type.sessionCount(),
                type.validityDays(), type.active(), type.packageType());
        }
        audit.record(actorId, "MAINTENANCE_CONFIGURATION_UPDATED", "MAINTENANCE_PACKAGE_RULES",
            null, Map.of(), Map.of("packageTypes", received), "4-3-2 package rules updated",
            "SUCCESS", null, null, null);
        return configuration();
    }

    @Transactional
    public Map<String, Object> assign(MaintenancePackageAssignRequest request, UUID actorId) {
        String type = request.packageType().trim().toUpperCase();
        if (!PACKAGE_TYPES.contains(type)) throw bad("Unsupported maintenance package type.");
        Map<String, Object> config = jdbc.query("""
            SELECT package_name,entitlement_sessions,validity_days
            FROM auralife.maintenance_package_sequence
            WHERE package_type=? AND active=true FOR UPDATE
            """, (rs, row) -> {
                Map<String, Object> value = new LinkedHashMap<>();
                value.put("name", rs.getString("package_name"));
                value.put("sessions", rs.getInt("entitlement_sessions"));
                value.put("validityDays", rs.getInt("validity_days"));
                return value;
            }, type).stream().findFirst().orElseThrow(() ->
                bad("This maintenance package type is not configured and active."));
        int sessions = (int) config.get("sessions");
        if (request.totalSessions() != sessions) {
            throw bad("The selected package's session count must match the configured business setting.");
        }
        LocalDate effectiveActivationDate = request.activationDate() == null
            ? LocalDate.now(com.auralife.api.time.IndiaTime.ZONE) : request.activationDate();
        if (request.expiryDate() != null
            && request.expiryDate().isBefore(effectiveActivationDate)) {
            throw bad("Expiry date cannot be before activation date.");
        }

        Map<String, Object> caseRow = jdbc.query("""
            SELECT ce.customer_id,ce.status,ce.consent_accepted,
              (SELECT count(*) FROM auralife.therapy_sessions ts
                WHERE ts.case_episode_id=ce.id AND ts.status='COMPLETED') AS completed_sessions,
              EXISTS (SELECT 1 FROM auralife.healing_checkpoints hc
                WHERE hc.case_episode_id=ce.id AND hc.checkpoint_type='FINAL_REVIEW'
                  AND hc.review_status='COMPLETED') AS final_review,
              EXISTS (SELECT 1 FROM auralife.invoices i WHERE i.case_episode_id=ce.id
                AND i.maintenance_package_id IS NULL AND i.status IN
                  ('UNPAID','PARTIALLY_PAID','OVERDUE')) AS outstanding
            FROM auralife.case_episodes ce WHERE ce.id=? FOR UPDATE
            """, (rs, row) -> {
                Map<String, Object> value = new LinkedHashMap<>();
                value.put("customerId", rs.getObject("customer_id", UUID.class));
                value.put("status", rs.getString("status"));
                value.put("consentAccepted", rs.getBoolean("consent_accepted"));
                value.put("completed", rs.getInt("completed_sessions"));
                value.put("finalReview", rs.getBoolean("final_review"));
                value.put("outstanding", rs.getBoolean("outstanding"));
                return value;
            }, request.caseEpisodeId()).stream().findFirst().orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", "Healing case was not found."));
        if (!request.customerId().equals(caseRow.get("customerId"))) {
            throw bad("Selected customer does not own the original healing case.");
        }

        Map<String, Object> eligibility = jdbc.queryForMap("""
            SELECT minimum_completed_sessions,require_final_review,
              require_no_outstanding_payment,require_customer_consent
            FROM auralife.maintenance_eligibility_rules
            WHERE active=true ORDER BY sequence_order LIMIT 1
            """);
        List<String> ineligibleReasons = new ArrayList<>();
        if (!Set.of("COMPLETED", "MAINTENANCE").contains(caseRow.get("status"))) {
            ineligibleReasons.add("The primary healing case is not complete.");
        }
        if ((int) caseRow.get("completed")
            < ((Number) eligibility.get("minimum_completed_sessions")).intValue()) {
            ineligibleReasons.add("The completed-session eligibility threshold has not been reached.");
        }
        if (Boolean.TRUE.equals(eligibility.get("require_final_review"))
            && !Boolean.TRUE.equals(caseRow.get("finalReview"))) {
            ineligibleReasons.add("The final case review is not complete.");
        }
        if (Boolean.TRUE.equals(eligibility.get("require_no_outstanding_payment"))
            && Boolean.TRUE.equals(caseRow.get("outstanding"))) {
            ineligibleReasons.add("The primary healing case has an outstanding invoice.");
        }
        if (Boolean.TRUE.equals(eligibility.get("require_customer_consent"))
            && !Boolean.TRUE.equals(caseRow.get("consentAccepted"))) {
            ineligibleReasons.add("Customer consent is not recorded on the original case.");
        }
        String overrideReason = trimToNull(request.eligibilityOverrideReason());
        if (!ineligibleReasons.isEmpty()
            && (!request.overrideEligibility() || overrideReason == null)) {
            throw new ApiException(HttpStatus.CONFLICT, "MAINTENANCE_NOT_ELIGIBLE",
                String.join(" ", ineligibleReasons) + " Admin override requires a reason.");
        }
        if (request.overrideEligibility() && overrideReason == null) {
            throw bad("A reason is required when overriding maintenance eligibility.");
        }

        UUID renewedFromId = request.renewedFromPackageId();
        String renewalReason = trimToNull(request.renewalReason());
        if (renewedFromId != null) {
            Map<String, Object> priorPackage = jdbc.query("""
                SELECT customer_id,case_episode_id,status
                FROM auralife.maintenance_packages WHERE id=? FOR UPDATE
                """, (rs, row) -> {
                    Map<String, Object> value = new LinkedHashMap<>();
                    value.put("customerId", rs.getObject("customer_id", UUID.class));
                    value.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                    value.put("status", rs.getString("status"));
                    return value;
                }, renewedFromId).stream().findFirst().orElseThrow(() ->
                    new ApiException(HttpStatus.NOT_FOUND, "RENEWAL_SOURCE_NOT_FOUND",
                        "The package selected for renewal was not found."));
            if (!request.customerId().equals(priorPackage.get("customerId"))
                || !request.caseEpisodeId().equals(priorPackage.get("caseEpisodeId"))
                || Set.of("CANCELLED", "REFUNDED").contains(priorPackage.get("status"))) {
                throw bad("A renewal must preserve the same customer and original case, and cannot renew a cancelled or refunded package.");
            }
            if (renewalReason == null) throw bad("A reason is required to record a package renewal.");
        } else if (renewalReason != null) {
            throw bad("Select the previous package when recording a renewal.");
        }

        long duplicateCount = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.maintenance_packages
            WHERE case_episode_id=?
              AND status IN ('PENDING_PAYMENT','ACTIVE','ON_HOLD','REFUND_PENDING')
            """, Long.class, request.caseEpisodeId());
        String duplicateReason = trimToNull(request.duplicateOverrideReason());
        boolean authorizedMultiple = request.allowMultiple() || renewedFromId != null;
        if (duplicateCount > 0 && (!authorizedMultiple
            || (duplicateReason == null && renewalReason == null))) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_MAINTENANCE_PACKAGE",
                "This case already has an open maintenance package. Admin authorization and a reason are required to assign another.");
        }
        if (request.allowMultiple() && duplicateReason == null && renewalReason == null) {
            throw bad("A reason is required when authorizing multiple maintenance packages.");
        }

        BigDecimal price = request.packagePrice().setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal discount = request.discountAmount() == null ? BigDecimal.ZERO
            : request.discountAmount().setScale(2, java.math.RoundingMode.HALF_UP);
        if (discount.compareTo(price) >= 0) throw bad("Discount must be less than the package price.");
        BigDecimal total = price.subtract(discount);
        if (request.activationDate() != null
            && request.activationDate().isBefore(LocalDate.now(com.auralife.api.time.IndiaTime.ZONE))) {
            throw bad("Activation date cannot be in the past.");
        }

        UUID packageId = UUID.randomUUID();
        String packageReference = "MP-" + packageId.toString().replace("-", "")
            .substring(0, 12).toUpperCase();
        String packageName = request.packageName().isBlank()
            ? (String) config.get("name") : request.packageName().trim();
        jdbc.update("""
            INSERT INTO auralife.maintenance_packages(
              id,package_reference,package_name,customer_id,case_episode_id,
              package_type,entitlement_sessions,used_sessions,status,created_by,
              list_price,discount_amount,final_amount,validity_days,activation_date,
              expiry_date,special_instructions,eligibility_override_reason,
              duplicate_override_reason,renewed_from_package_id,renewal_reason
            ) VALUES (?,?,?,?,?,?,?,0,'PENDING_PAYMENT',?,?,?,?,?,?,?,?,?,?,?,?)
            """, packageId, packageReference, packageName, request.customerId(),
            request.caseEpisodeId(), type, sessions, actorId, price, discount, total,
            config.get("validityDays"), request.activationDate(), request.expiryDate(),
            trimToNull(request.specialInstructions()), overrideReason, duplicateReason,
            renewedFromId, renewalReason);

        Map<String, Object> invoice = billing.createMaintenanceInvoice(packageId, actorId);
        UUID invoiceId = (UUID) invoice.get("id");
        jdbc.update("UPDATE auralife.maintenance_packages SET invoice_id=? WHERE id=?",
            invoiceId, packageId);
        Map<String, Object> assignment = new LinkedHashMap<>();
        assignment.put("status", "PENDING_PAYMENT");
        assignment.put("packageReference", packageReference);
        assignment.put("packageType", type);
        assignment.put("totalSessions", sessions);
        assignment.put("finalAmount", total);
        assignment.put("invoiceId", invoiceId);
        assignment.put("renewedFromPackageId", renewedFromId);
        recordEvent(packageId, actorId, "PACKAGE_ASSIGNED", null,
            assignment,
            renewalReason != null ? renewalReason : duplicateReason != null
                ? duplicateReason : overrideReason);
        audit.record(actorId, "MAINTENANCE_PACKAGE_ASSIGNED", "MAINTENANCE_PACKAGE",
            packageId, Map.of(), Map.of("packageReference", packageReference,
                "customerId", request.customerId(), "caseEpisodeId", request.caseEpisodeId(),
                "packageType", type, "invoiceId", invoiceId),
            renewalReason != null ? renewalReason : duplicateReason != null
                ? duplicateReason : overrideReason,
            "SUCCESS", null, null, null);
        return detail(packageId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(UUID packageId) {
        Map<String, Object> result = jdbc.query("""
            SELECT mp.*,c.full_name AS customer_name,c.phone_e164,c.guest_email,
              ce.case_ref,ce.title AS case_name,ce.status AS case_status,
              ce.healer_id, h.display_name AS healer_name,
              i.invoice_number,i.status AS invoice_status,i.total_amount AS invoice_total,
              COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0) AS paid_amount
            FROM auralife.maintenance_packages mp
            JOIN auralife.customers c ON c.id=mp.customer_id
            JOIN auralife.case_episodes ce ON ce.id=mp.case_episode_id
            LEFT JOIN auralife.healers h ON h.id=ce.healer_id
            LEFT JOIN auralife.invoices i ON i.id=mp.invoice_id
            WHERE mp.id=?
            """, (rs, row) -> detailMap(rs), packageId)
            .stream().findFirst().orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "MAINTENANCE_PACKAGE_NOT_FOUND",
                    "Maintenance package was not found."));

        result.put("sessions", jdbc.query("""
            SELECT mps.therapy_session_id,mps.session_number,mps.used_at,mps.reversed_at,
              ts.status AS session_status,a.id AS appointment_id,a.booking_reference,
              a.session_type,a.scheduled_start_at,a.scheduled_end_at,
              h.display_name AS healer_name
            FROM auralife.maintenance_package_sessions mps
            JOIN auralife.therapy_sessions ts ON ts.id=mps.therapy_session_id
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            LEFT JOIN auralife.healers h ON h.id=a.healer_id
            WHERE mps.package_id=?
            ORDER BY mps.session_number,mps.used_at
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
                item.put("sessionNumber", rs.getObject("session_number"));
                item.put("usedAt", rs.getObject("used_at"));
                item.put("reversedAt", rs.getObject("reversed_at"));
                item.put("sessionStatus", rs.getString("session_status"));
                item.put("appointmentId", rs.getObject("appointment_id", UUID.class));
                item.put("bookingReference", rs.getString("booking_reference"));
                item.put("sessionType", rs.getString("session_type"));
                item.put("scheduledStartAt", rs.getObject("scheduled_start_at"));
                item.put("scheduledEndAt", rs.getObject("scheduled_end_at"));
                item.put("healerName", rs.getString("healer_name"));
                return item;
            }, packageId));
        result.put("upcomingAppointments", jdbc.query("""
            SELECT a.id,a.booking_reference,a.session_type,a.scheduled_start_at,
              a.scheduled_end_at,h.display_name AS healer_name
            FROM auralife.appointments a LEFT JOIN auralife.healers h ON h.id=a.healer_id
            WHERE a.maintenance_package_id=? AND a.status IN ('CONFIRMED','RESCHEDULED')
              AND a.scheduled_start_at >= now()
            ORDER BY a.scheduled_start_at
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("appointmentId", rs.getObject("id", UUID.class));
                item.put("bookingReference", rs.getString("booking_reference"));
                item.put("sessionType", rs.getString("session_type"));
                item.put("scheduledStartAt", rs.getObject("scheduled_start_at"));
                item.put("scheduledEndAt", rs.getObject("scheduled_end_at"));
                item.put("healerName", rs.getString("healer_name"));
                return item;
            }, packageId));
        result.put("paymentHistory", jdbc.query("""
            SELECT p.id,p.amount,p.currency,p.status,p.payment_method,p.payment_reference,
              p.paid_at,p.created_at,i.invoice_number
            FROM auralife.payments p JOIN auralife.invoices i ON i.id=p.invoice_id
            WHERE i.maintenance_package_id=?
            ORDER BY p.created_at DESC
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("paymentId", rs.getObject("id", UUID.class));
                item.put("amount", rs.getBigDecimal("amount"));
                item.put("currency", rs.getString("currency").trim());
                item.put("status", rs.getString("status"));
                item.put("method", rs.getString("payment_method"));
                item.put("reference", rs.getString("payment_reference"));
                item.put("paidAt", rs.getObject("paid_at"));
                item.put("createdAt", rs.getObject("created_at"));
                item.put("invoiceNumber", rs.getString("invoice_number"));
                return item;
            }, packageId));
        result.put("refundHistory", jdbc.query("""
            SELECT r.id,r.payment_id,r.amount,r.reason,r.status,r.refund_reference,
              r.requested_at,r.completed_at
            FROM auralife.refund_requests r JOIN auralife.invoices i ON i.id=r.invoice_id
            WHERE i.maintenance_package_id=? ORDER BY r.requested_at DESC
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("refundId", rs.getObject("id", UUID.class));
                item.put("paymentId", rs.getObject("payment_id", UUID.class));
                item.put("amount", rs.getBigDecimal("amount"));
                item.put("reason", rs.getString("reason"));
                item.put("status", rs.getString("status"));
                item.put("reference", rs.getString("refund_reference"));
                item.put("requestedAt", rs.getObject("requested_at"));
                item.put("completedAt", rs.getObject("completed_at"));
                return item;
            }, packageId));
        result.put("history", jdbc.query("""
            SELECT id,event_type,actor_user_id,reason,previous_value,new_value,created_at
            FROM auralife.maintenance_package_events
            WHERE package_id=? ORDER BY created_at DESC
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("eventType", rs.getString("event_type"));
                item.put("actorUserId", rs.getObject("actor_user_id", UUID.class));
                item.put("reason", rs.getString("reason"));
                item.put("previousValue", rs.getObject("previous_value"));
                item.put("newValue", rs.getObject("new_value"));
                item.put("createdAt", rs.getObject("created_at"));
                return item;
            }, packageId));
        result.put("renewalHistory", jdbc.query("""
            SELECT id,package_reference,package_name,status,created_at
            FROM auralife.maintenance_packages
            WHERE renewed_from_package_id=? ORDER BY created_at DESC
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("packageReference", rs.getString("package_reference"));
                item.put("packageName", rs.getString("package_name"));
                item.put("status", rs.getString("status"));
                item.put("createdAt", rs.getObject("created_at"));
                return item;
            }, packageId));
        return result;
    }

    @Transactional
    public Map<String, Object> extend(UUID packageId, MaintenancePackageExtensionRequest request,
        UUID actorId) {
        Map<String, Object> packageRow = lockPackage(packageId);
        if (Set.of("CANCELLED", "REFUNDED", "FULLY_UTILIZED", "REFUND_PENDING")
            .contains(packageRow.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "PACKAGE_CANNOT_BE_EXTENDED",
                "Cancelled, refunded, refund-pending and fully utilized packages cannot be extended.");
        }
        LocalDate currentExpiry = (LocalDate) packageRow.get("expiryDate");
        if (currentExpiry != null && !request.expiryDate().isAfter(currentExpiry)) {
            throw bad("The extended expiry date must be later than the current expiry date.");
        }
        if (request.expiryDate().isBefore(LocalDate.now(com.auralife.api.time.IndiaTime.ZONE))) {
            throw bad("Expiry date cannot be in the past.");
        }
        jdbc.update("""
            UPDATE auralife.maintenance_packages
            SET expiry_date=?,expires_at=?::date::timestamptz,
              status=CASE WHEN status='EXPIRED' THEN 'ACTIVE' ELSE status END,
              updated_at=now()
            WHERE id=?
            """, request.expiryDate(), request.expiryDate(), packageId);
        recordEvent(packageId, actorId, "VALIDITY_EXTENDED",
            Map.of("expiryDate", currentExpiry == null ? "" : currentExpiry.toString()),
            Map.of("expiryDate", request.expiryDate().toString()), request.reason().trim());
        audit.record(actorId, "MAINTENANCE_VALIDITY_EXTENDED", "MAINTENANCE_PACKAGE",
            packageId, Map.of("expiryDate", currentExpiry == null ? "" : currentExpiry.toString()),
            Map.of("expiryDate", request.expiryDate().toString()), request.reason().trim(),
            "SUCCESS", null, null, null);
        return detail(packageId);
    }

    @Transactional
    public Map<String, Object> updateStatus(UUID packageId,
        MaintenancePackageStatusRequest request, UUID actorId) {
        String nextStatus = request.status().trim().toUpperCase();
        if (!Set.of("ACTIVE", "ON_HOLD", "CANCELLED", "REFUND_PENDING", "REFUNDED").contains(nextStatus)) {
            throw bad("Status can only be changed to active, on hold, cancelled, refund pending or refunded.");
        }
        Map<String, Object> current = lockPackage(packageId);
        String oldStatus = (String) current.get("status");
        if ("ACTIVE".equals(nextStatus) && !"ACTIVE".equals(oldStatus)) {
            Long paidCount = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.payments p
                JOIN auralife.invoices i ON i.id=p.invoice_id
                WHERE i.maintenance_package_id=? AND p.status='PAID'
                """, Long.class, packageId);
            if (paidCount == null || paidCount == 0) {
                throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_NOT_CONFIRMED",
                    "A verified payment is required before activating this package.");
            }
        }
        if ("REFUNDED".equals(nextStatus)) {
            BigDecimal completedRefunds = jdbc.queryForObject("""
                SELECT COALESCE(sum(r.amount),0) FROM auralife.refund_requests r
                JOIN auralife.invoices i ON i.id=r.invoice_id
                WHERE i.maintenance_package_id=? AND r.status='COMPLETED'
                """, BigDecimal.class, packageId);
            BigDecimal packageAmount = jdbc.queryForObject("""
                SELECT final_amount FROM auralife.maintenance_packages WHERE id=?
                """, BigDecimal.class, packageId);
            if (completedRefunds == null || completedRefunds.compareTo(packageAmount) < 0) {
                throw new ApiException(HttpStatus.CONFLICT, "REFUND_NOT_CONFIRMED",
                    "A completed refund for the full package amount from the billing module is required.");
            }
        }
        if (Set.of("ON_HOLD", "CANCELLED", "REFUND_PENDING", "REFUNDED").contains(nextStatus)) {
            Long upcoming = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.appointments
                WHERE maintenance_package_id=? AND status IN ('CONFIRMED','RESCHEDULED')
                  AND scheduled_start_at >= now()
                """, Long.class, packageId);
            if (upcoming != null && upcoming > 0) {
                throw new ApiException(HttpStatus.CONFLICT, "MAINTENANCE_APPOINTMENTS_PENDING",
                    "Reschedule or cancel upcoming bookings through the existing Calendar before changing package status.");
            }
        }
        jdbc.update("""
            UPDATE auralife.maintenance_packages SET status=?,updated_at=now() WHERE id=?
            """, nextStatus, packageId);
        recordEvent(packageId, actorId, "STATUS_CHANGED",
            Map.of("status", oldStatus), Map.of("status", nextStatus), request.reason().trim());
        audit.record(actorId, "MAINTENANCE_PACKAGE_STATUS_CHANGED", "MAINTENANCE_PACKAGE",
            packageId, Map.of("status", oldStatus), Map.of("status", nextStatus),
            request.reason().trim(), "SUCCESS", null, null, null);
        return detail(packageId);
    }

    @Transactional
    public Map<String, Object> linkAppointment(UUID packageId, UUID appointmentId, UUID actorId) {
        Map<String, Object> packageRow = lockPackage(packageId);
        if (!"ACTIVE".equals(packageRow.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "PACKAGE_NOT_ACTIVE",
                "Only an active maintenance package can be linked to a booking.");
        }
        int usedSessions = jdbc.queryForObject("""
            SELECT used_sessions FROM auralife.maintenance_packages
            WHERE id=? FOR UPDATE
            """, Integer.class, packageId);
        int scheduledSessions = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.appointments
            WHERE maintenance_package_id=? AND status IN ('CONFIRMED','RESCHEDULED')
            """, Integer.class, packageId);
        int totalSessions = jdbc.queryForObject("""
            SELECT entitlement_sessions FROM auralife.maintenance_packages WHERE id=?
            """, Integer.class, packageId);
        if (usedSessions + scheduledSessions >= totalSessions) {
            throw new ApiException(HttpStatus.CONFLICT, "PACKAGE_ENTITLEMENT_EXCEEDED",
                "No unconsumed maintenance sessions are available for scheduling.");
        }
        Map<String, Object> appointment = jdbc.query("""
            SELECT id,customer_id,case_episode_id,status,booking_type,scheduled_start_at
            FROM auralife.appointments WHERE id=? FOR UPDATE
            """, (rs, row) -> {
                Map<String, Object> value = new LinkedHashMap<>();
                value.put("id", rs.getObject("id", UUID.class));
                value.put("customerId", rs.getObject("customer_id", UUID.class));
                value.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                value.put("status", rs.getString("status"));
                value.put("bookingType", rs.getString("booking_type"));
                value.put("scheduledStartAt", rs.getObject("scheduled_start_at",
                    java.time.OffsetDateTime.class));
                return value;
            }, appointmentId).stream().findFirst().orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "APPOINTMENT_NOT_FOUND", "Booking was not found."));
        if (!packageRow.get("customerId").equals(appointment.get("customerId"))
            || !packageRow.get("caseEpisodeId").equals(appointment.get("caseEpisodeId"))) {
            throw bad("Booking must belong to this package's customer and original healing case.");
        }
        if (!Set.of("CONFIRMED", "RESCHEDULED").contains(appointment.get("status"))
            || Set.of("FREE_SAMPLE", "FREE_TRIAL", "THURSDAY_CAMP").contains(appointment.get("bookingType"))) {
            throw bad("Only a confirmed, non-trial booking can be linked to a maintenance package.");
        }
        java.time.OffsetDateTime scheduledStart =
            (java.time.OffsetDateTime) appointment.get("scheduledStartAt");
        if (scheduledStart == null || !scheduledStart.isAfter(
            java.time.OffsetDateTime.now(com.auralife.api.time.IndiaTime.ZONE))) {
            throw bad("Only a future confirmed booking can be linked as a maintenance session.");
        }
        if (jdbc.queryForObject("""
            SELECT count(*) FROM auralife.healing_plan_sessions
            WHERE appointment_id=? AND status <> 'CANCELLED'
            """, Long.class, appointmentId) > 0) {
            throw bad("A booking assigned to a regular healing package cannot consume maintenance sessions.");
        }
        int sequence = usedSessions + scheduledSessions + 1;
        int sessionUpdated = jdbc.update("""
            UPDATE auralife.therapy_sessions
            SET case_episode_id=COALESCE(case_episode_id,?),updated_at=now()
            WHERE appointment_id=? AND status='SCHEDULED'
            """, packageRow.get("caseEpisodeId"), appointmentId);
        if (sessionUpdated != 1) {
            throw new ApiException(HttpStatus.CONFLICT, "BOOKING_SESSION_UNAVAILABLE",
                "The confirmed booking does not have a schedulable therapy session.");
        }
        int updated = jdbc.update("""
            UPDATE auralife.appointments
            SET maintenance_package_id=?,maintenance_session_number=?,updated_at=now()
            WHERE id=? AND maintenance_package_id IS NULL
            """, packageId, sequence, appointmentId);
        if (updated != 1) {
            throw new ApiException(HttpStatus.CONFLICT, "BOOKING_ALREADY_LINKED",
                "This booking is already linked to a package.");
        }
        recordEvent(packageId, actorId, "APPOINTMENT_LINKED", Map.of(),
            Map.of("appointmentId", appointmentId), "Linked through the existing booking system");
        audit.record(actorId, "MAINTENANCE_APPOINTMENT_LINKED", "MAINTENANCE_PACKAGE",
            packageId, Map.of(), Map.of("appointmentId", appointmentId),
            "Existing confirmed booking linked to maintenance package", "SUCCESS",
            null, null, null);
        return detail(packageId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> customerPackages(UUID userId) {
        return jdbc.query("""
            SELECT mp.id,mp.package_reference,mp.package_name,mp.package_type,
              mp.entitlement_sessions,mp.used_sessions,mp.status,mp.activation_date,
              mp.expiry_date,c.id AS customer_id,c.full_name AS customer_name,
              ce.id AS case_episode_id,ce.case_ref
            FROM auralife.maintenance_packages mp
            JOIN auralife.customers c ON c.id=mp.customer_id
            JOIN auralife.case_episodes ce ON ce.id=mp.case_episode_id
            WHERE c.user_id=? AND mp.status NOT IN ('CANCELLED','REFUNDED')
            ORDER BY mp.created_at DESC
            """, this::packageListItem, userId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> healerPackages(UUID userId) {
        return jdbc.query("""
            SELECT mp.id,mp.package_reference,mp.package_name,mp.package_type,
              mp.entitlement_sessions,mp.used_sessions,mp.status,mp.activation_date,
              mp.expiry_date,c.id AS customer_id,c.full_name AS customer_name,
              ce.id AS case_episode_id,ce.case_ref
            FROM auralife.maintenance_packages mp
            JOIN auralife.customers c ON c.id=mp.customer_id
            JOIN auralife.case_episodes ce ON ce.id=mp.case_episode_id
            JOIN auralife.healers h ON h.id=ce.healer_id
            WHERE h.user_id=? AND mp.status NOT IN ('CANCELLED','REFUNDED')
            ORDER BY mp.created_at DESC
            """, this::packageListItem, userId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> customerDetail(UUID packageId, UUID userId) {
        requirePackageAccess("""
            SELECT count(*) FROM auralife.maintenance_packages mp
            JOIN auralife.customers c ON c.id=mp.customer_id
            WHERE mp.id=? AND c.user_id=?
            """, packageId, userId);
        return detail(packageId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> healerDetail(UUID packageId, UUID userId) {
        requirePackageAccess("""
            SELECT count(*) FROM auralife.maintenance_packages mp
            JOIN auralife.case_episodes ce ON ce.id=mp.case_episode_id
            JOIN auralife.healers h ON h.id=ce.healer_id
            WHERE mp.id=? AND h.user_id=?
            """, packageId, userId);
        Map<String, Object> result = detail(packageId);
        result.remove("listPrice");
        result.remove("discountAmount");
        result.remove("finalAmount");
        result.remove("amountPaid");
        result.remove("outstandingAmount");
        result.remove("invoiceId");
        result.remove("invoiceNumber");
        result.remove("invoiceStatus");
        result.remove("paymentHistory");
        result.remove("refundHistory");
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> reports() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("summary", jdbc.queryForMap("""
            SELECT count(*) AS total_packages,
              count(DISTINCT customer_id) FILTER (WHERE status='ACTIVE') AS active_customers,
              COALESCE(sum(entitlement_sessions),0) AS sessions_purchased,
              COALESCE(sum(used_sessions),0) AS sessions_completed,
              COALESCE(sum(GREATEST(entitlement_sessions-used_sessions,0)),0) AS remaining_sessions,
              COALESCE(sum(final_amount),0) AS package_sales,
              COALESCE(100.0 * count(*) FILTER (WHERE EXISTS (
                SELECT 1 FROM auralife.maintenance_packages prior
                WHERE prior.customer_id=mp.customer_id
                  AND prior.case_episode_id=mp.case_episode_id
                  AND prior.created_at < mp.created_at
                  AND prior.status NOT IN ('CANCELLED','REFUNDED')
              )) / NULLIF(count(*),0),0) AS renewal_rate_percent
            FROM auralife.maintenance_packages mp WHERE status <> 'CANCELLED'
            """));
        result.put("expiryReport", jdbc.query("""
            SELECT mp.id,mp.package_reference,mp.package_name,mp.status,mp.expiry_date,
              GREATEST(mp.entitlement_sessions-mp.used_sessions,0) AS remaining_sessions,
              c.full_name AS customer_name,c.phone_e164,ce.case_ref
            FROM auralife.maintenance_packages mp
            JOIN auralife.customers c ON c.id=mp.customer_id
            JOIN auralife.case_episodes ce ON ce.id=mp.case_episode_id
            WHERE mp.status='ACTIVE' AND mp.expiry_date BETWEEN current_date AND current_date + 60
            ORDER BY mp.expiry_date
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("packageReference", rs.getString("package_reference"));
                item.put("packageName", rs.getString("package_name"));
                item.put("status", rs.getString("status"));
                item.put("expiryDate", rs.getObject("expiry_date", LocalDate.class));
                item.put("remainingSessions", rs.getInt("remaining_sessions"));
                item.put("customerName", rs.getString("customer_name"));
                item.put("phone", rs.getString("phone_e164"));
                item.put("caseRef", rs.getString("case_ref"));
                return item;
            }));
        result.put("utilization", jdbc.query("""
            SELECT mp.package_type,mp.package_name,count(*) AS packages,
              COALESCE(sum(mp.entitlement_sessions),0) AS sessions_purchased,
              COALESCE(sum(mp.used_sessions),0) AS sessions_used,
              COALESCE(sum(GREATEST(mp.entitlement_sessions-mp.used_sessions,0)),0) AS sessions_remaining
            FROM auralife.maintenance_packages mp
            WHERE mp.status <> 'CANCELLED'
            GROUP BY mp.package_type,mp.package_name ORDER BY mp.package_type
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("packageType", rs.getString("package_type"));
                item.put("packageName", rs.getString("package_name"));
                item.put("packages", rs.getLong("packages"));
                item.put("sessionsPurchased", rs.getLong("sessions_purchased"));
                item.put("sessionsUsed", rs.getLong("sessions_used"));
                item.put("sessionsRemaining", rs.getLong("sessions_remaining"));
                return item;
            }));
        result.put("financials", jdbc.queryForMap("""
            SELECT COALESCE(sum(i.total_amount),0) AS sales,
              COALESCE(sum((SELECT sum(p.amount) FROM auralife.payments p
                WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED'))
                - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                  WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)),0) AS revenue_collected,
              COALESCE(sum(GREATEST(i.total_amount
                - COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                  WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                  WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0)),0) AS outstanding
            FROM auralife.invoices i WHERE i.maintenance_package_id IS NOT NULL
              AND i.status <> 'CANCELLED'
            """));
        return result;
    }

    private Map<String, Object> lockPackage(UUID id) {
        return jdbc.query("""
            SELECT id,customer_id,case_episode_id,status,expiry_date
            FROM auralife.maintenance_packages WHERE id=? FOR UPDATE
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("customerId", rs.getObject("customer_id", UUID.class));
                item.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                item.put("status", rs.getString("status"));
                item.put("expiryDate", rs.getObject("expiry_date", LocalDate.class));
                return item;
            }, id).stream().findFirst().orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "MAINTENANCE_PACKAGE_NOT_FOUND",
                    "Maintenance package was not found."));
    }

    private void requirePackageAccess(String query, UUID packageId, UUID userId) {
        Long count = jdbc.queryForObject(query, Long.class, packageId, userId);
        if (count == null || count == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "MAINTENANCE_PACKAGE_NOT_FOUND",
                "Maintenance package was not found.");
        }
    }

    private Map<String, Object> packageListItem(ResultSet rs, int row) throws SQLException {
        Map<String, Object> item = new LinkedHashMap<>();
        LocalDate expiry = rs.getObject("expiry_date", LocalDate.class);
        item.put("id", rs.getObject("id", UUID.class));
        item.put("packageReference", rs.getString("package_reference"));
        item.put("packageName", rs.getString("package_name"));
        item.put("packageType", rs.getString("package_type"));
        item.put("totalSessions", rs.getInt("entitlement_sessions"));
        item.put("sessionsUsed", rs.getInt("used_sessions"));
        item.put("sessionsRemaining", Math.max(0,
            rs.getInt("entitlement_sessions") - rs.getInt("used_sessions")));
        item.put("status", effectiveStatus(rs.getString("status"), expiry,
            rs.getInt("entitlement_sessions"), rs.getInt("used_sessions")));
        item.put("activationDate", rs.getObject("activation_date", LocalDate.class));
        item.put("expiryDate", expiry);
        item.put("remainingValidityDays", expiry == null ? null
            : Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(
                LocalDate.now(com.auralife.api.time.IndiaTime.ZONE), expiry)));
        item.put("customerId", rs.getObject("customer_id", UUID.class));
        item.put("customerName", rs.getString("customer_name"));
        item.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
        item.put("caseRef", rs.getString("case_ref"));
        if (hasColumn(rs, "created_at")) item.put("createdAt", rs.getObject("created_at"));
        if (hasColumn(rs, "final_amount")) item.put("finalAmount", rs.getBigDecimal("final_amount"));
        if (hasColumn(rs, "amount_paid")) {
            BigDecimal paid = rs.getBigDecimal("amount_paid");
            item.put("amountPaid", paid == null ? BigDecimal.ZERO : paid.max(BigDecimal.ZERO));
            BigDecimal total = rs.getBigDecimal("final_amount");
            item.put("outstandingAmount", total == null ? null
                : total.subtract(paid == null ? BigDecimal.ZERO : paid).max(BigDecimal.ZERO));
        }
        return item;
    }

    private Map<String, Object> detailMap(ResultSet rs) throws SQLException {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", rs.getObject("id", UUID.class));
        item.put("packageReference", rs.getString("package_reference"));
        item.put("packageName", rs.getString("package_name"));
        item.put("packageType", rs.getString("package_type"));
        item.put("customerId", rs.getObject("customer_id", UUID.class));
        item.put("customerName", rs.getString("customer_name"));
        item.put("customerPhone", rs.getString("phone_e164"));
        item.put("customerEmail", rs.getString("guest_email"));
        item.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
        item.put("caseRef", rs.getString("case_ref"));
        item.put("caseName", rs.getString("case_name"));
        item.put("caseStatus", rs.getString("case_status"));
        item.put("healerId", rs.getObject("healer_id", UUID.class));
        item.put("healerName", rs.getString("healer_name"));
        item.put("totalSessions", rs.getInt("entitlement_sessions"));
        item.put("sessionsUsed", rs.getInt("used_sessions"));
        item.put("sessionsRemaining", Math.max(0,
            rs.getInt("entitlement_sessions") - rs.getInt("used_sessions")));
        item.put("status", effectiveStatus(rs.getString("status"),
            rs.getObject("expiry_date", LocalDate.class),
            rs.getInt("entitlement_sessions"), rs.getInt("used_sessions")));
        item.put("listPrice", rs.getBigDecimal("list_price"));
        item.put("discountAmount", rs.getBigDecimal("discount_amount"));
        item.put("finalAmount", rs.getBigDecimal("final_amount"));
        BigDecimal paid = rs.getBigDecimal("paid_amount");
        item.put("amountPaid", paid == null ? BigDecimal.ZERO : paid.max(BigDecimal.ZERO));
        BigDecimal finalAmount = rs.getBigDecimal("final_amount");
        item.put("outstandingAmount", finalAmount.subtract(paid == null ? BigDecimal.ZERO : paid)
            .max(BigDecimal.ZERO));
        item.put("invoiceId", rs.getObject("invoice_id", UUID.class));
        item.put("invoiceNumber", rs.getString("invoice_number"));
        item.put("invoiceStatus", rs.getString("invoice_status"));
        item.put("validityDays", rs.getInt("validity_days"));
        item.put("activationDate", rs.getObject("activation_date", LocalDate.class));
        item.put("expiryDate", rs.getObject("expiry_date", LocalDate.class));
        LocalDate expiry = rs.getObject("expiry_date", LocalDate.class);
        item.put("remainingValidityDays", expiry == null ? null
            : Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(
                LocalDate.now(com.auralife.api.time.IndiaTime.ZONE), expiry)));
        item.put("assignedBy", rs.getObject("created_by", UUID.class));
        item.put("specialInstructions", rs.getString("special_instructions"));
        item.put("eligibilityOverrideReason", rs.getString("eligibility_override_reason"));
        item.put("duplicateOverrideReason", rs.getString("duplicate_override_reason"));
        item.put("renewedFromPackageId", rs.getObject("renewed_from_package_id", UUID.class));
        item.put("renewalReason", rs.getString("renewal_reason"));
        item.put("createdAt", rs.getObject("created_at"));
        item.put("activatedAt", rs.getObject("activated_at"));
        return item;
    }

    private String effectiveStatus(String status, LocalDate expiry, int total, int used) {
        if ("ACTIVE".equals(status) && expiry != null
            && expiry.isBefore(LocalDate.now(com.auralife.api.time.IndiaTime.ZONE))) {
            return "EXPIRED";
        }
        if ("ACTIVE".equals(status) && used >= total) return "FULLY_UTILIZED";
        return status;
    }

    private boolean hasColumn(ResultSet rs, String column) throws SQLException {
        for (int index = 1; index <= rs.getMetaData().getColumnCount(); index++) {
            if (column.equalsIgnoreCase(rs.getMetaData().getColumnLabel(index))) return true;
        }
        return false;
    }

    private void recordEvent(UUID packageId, UUID actorId, String event,
        Map<String, ?> before, Map<String, ?> after, String reason) {
        jdbc.update("""
            INSERT INTO auralife.maintenance_package_events(
              package_id,event_type,actor_user_id,reason,previous_value,new_value)
            VALUES (?,?,?, ?,?::jsonb,?::jsonb)
            """, packageId, event, actorId, trimToNull(reason), json(before), json(after));
    }

    private String json(Map<String, ?> value) {
        if (value == null) return "{}";
        try {
            return new tools.jackson.databind.ObjectMapper().writeValueAsString(value);
        } catch (tools.jackson.core.JacksonException exception) {
            throw new IllegalArgumentException("Maintenance package history could not be serialized.", exception);
        }
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ApiException bad(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_MAINTENANCE_PACKAGE", message);
    }
}
