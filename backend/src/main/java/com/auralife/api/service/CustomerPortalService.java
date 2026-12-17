package com.auralife.api.service;

import com.auralife.api.dto.CustomerPortalFeedbackRequest;
import com.auralife.api.dto.CustomerPortalRequestStatus;
import com.auralife.api.dto.CustomerPortalSupportRequest;
import com.auralife.api.dto.CustomerProfileChangeRequest;
import com.auralife.api.entity.Customer;
import com.auralife.api.exception.ApiException;
import com.auralife.api.phone.PhoneNumberSupport;
import com.auralife.api.repository.CustomerRepository;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class CustomerPortalService {
    private static final Set<String> PROFILE_FIELDS = Set.of(
        "fullName", "phoneE164", "email", "dateOfBirth", "preferredLanguage",
        "addressLine", "area", "city", "state", "postalCode", "country"
    );

    private final JdbcTemplate jdbc;
    private final CustomerRepository customers;
    private final AuditTrailService audit;
    private final ObjectMapper objectMapper;
    private final BillingDocumentService billingDocuments;

    public CustomerPortalService(
        JdbcTemplate jdbc,
        CustomerRepository customers,
        AuditTrailService audit,
        ObjectMapper objectMapper,
        BillingDocumentService billingDocuments
    ) {
        this.jdbc = jdbc;
        this.customers = customers;
        this.audit = audit;
        this.objectMapper = objectMapper;
        this.billingDocuments = billingDocuments;
    }

    @Transactional
    public Map<String, Object> overview(UUID userId) {
        UUID customerId = customerId(userId);
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, Object> profile = jdbc.queryForMap("""
            SELECT c.id AS customer_id, c.full_name, c.phone_e164,
                   COALESCE(u.email, c.guest_email) AS email, c.date_of_birth,
                   c.preferred_language, ca.address_line, ca.area, ca.city,
                   ca.state, ca.postal_code, ca.country
            FROM auralife.customers c
            LEFT JOIN auralife.users u ON u.id = c.user_id
            LEFT JOIN auralife.customer_addresses ca
              ON ca.customer_id = c.id AND ca.is_primary = true
            WHERE c.id = ?
            """, customerId);
        List<Map<String, Object>> cases = jdbc.queryForList("""
            SELECT ce.id, ce.case_ref, ce.title,
                   COALESCE(ce.primary_wellness_concern, ce.primary_ailment) AS primary_concern,
                   ce.start_date, ce.status,
                   COALESCE(pt.title, p.slug) AS package_name,
                   p.session_count AS total_sessions,
                   (SELECT count(*) FROM auralife.appointments a
                    JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
                    WHERE a.case_episode_id = ce.id AND a.customer_id = ce.customer_id
                      AND ts.status = 'COMPLETED') AS completed_sessions,
                   CASE WHEN p.session_count IS NULL THEN NULL ELSE GREATEST(
                     p.session_count - (SELECT count(*) FROM auralife.appointments a
                       JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
                       WHERE a.case_episode_id = ce.id AND a.customer_id = ce.customer_id
                         AND ts.status = 'COMPLETED' AND a.booking_type <> 'FREE_TRIAL'), 0) END AS remaining_sessions,
                   (SELECT min(a.scheduled_start_at) FROM auralife.appointments a
                    WHERE a.case_episode_id = ce.id AND a.customer_id = ce.customer_id
                      AND a.status IN ('CONFIRMED', 'RESCHEDULED')
                      AND a.scheduled_start_at >= now()) AS next_session_at
            FROM auralife.case_episodes ce
            LEFT JOIN auralife.programs p ON p.id = COALESCE(ce.program_id, (
                SELECT hp.program_id FROM auralife.healing_plans hp
                WHERE hp.case_episode_id = ce.id AND hp.customer_id = ce.customer_id
                ORDER BY hp.updated_at DESC LIMIT 1
            ))
            LEFT JOIN auralife.program_translations pt
              ON pt.program_id = p.id AND pt.locale = 'en'
            WHERE ce.customer_id = ? AND ce.status <> 'DRAFT'
            ORDER BY ce.updated_at DESC
            """, customerId);
        List<Map<String, Object>> bookings = jdbc.queryForList("""
            SELECT a.id, a.booking_reference, a.requested_start_at, a.scheduled_start_at,
                    a.scheduled_end_at, a.session_type, a.status, a.booking_type,
                    a.case_episode_id, ce.case_ref, ce.title AS case_name,
                    COALESCE(a.duration_minutes,a.trial_duration_minutes) AS duration_minutes,
                    a.trial_language, a.trial_primary_concern, a.trial_special_instructions,
                    a.healer_id, h.display_name AS healer_name,
                   COALESCE(pt.title, p.slug) AS program_name,
                   CASE
                     WHEN a.booking_type = 'FREE_TRIAL' THEN 'FREE_TRIAL'
                     WHEN EXISTS (SELECT 1 FROM auralife.payments py
                       WHERE py.appointment_id = a.id AND py.status = 'PAID') THEN 'PAID'
                     WHEN EXISTS (SELECT 1 FROM auralife.payments py
                       WHERE py.appointment_id = a.id AND py.status = 'PENDING') THEN 'PENDING'
                     WHEN EXISTS (SELECT 1 FROM auralife.payments py
                       WHERE py.appointment_id = a.id) THEN 'UNPAID'
                     ELSE 'NOT_RECORDED'
                   END AS payment_status
            FROM auralife.appointments a
            LEFT JOIN auralife.case_episodes ce ON ce.id=a.case_episode_id
            LEFT JOIN auralife.program_translations pt
              ON pt.program_id = a.program_id AND pt.locale = 'en'
            LEFT JOIN auralife.programs p ON p.id = a.program_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            WHERE a.customer_id = ?
            ORDER BY COALESCE(a.scheduled_start_at, a.requested_start_at) DESC
            """, customerId);
        List<Map<String, Object>> rescheduleRequests = jdbc.queryForList("""
            SELECT r.id, r.appointment_id, a.booking_reference, r.reason, r.remarks,
                   r.status, r.requested_at, r.decided_at, r.decision_notes
            FROM auralife.appointment_reschedule_requests r
            JOIN auralife.appointments a ON a.id = r.appointment_id
            WHERE a.customer_id = ?
            ORDER BY r.requested_at DESC
            """, customerId);
        List<Map<String, Object>> sessions = jdbc.queryForList("""
            SELECT ts.id, a.case_episode_id, ce.case_ref,
                   a.healer_id, h.display_name AS healer_name,
                   CASE WHEN a.booking_type='FREE_TRIAL' THEN NULL
                     ELSE COALESCE(ts.session_number, row_number() OVER (PARTITION BY a.case_episode_id
                       ORDER BY COALESCE(a.scheduled_start_at, a.requested_start_at), ts.created_at))
                   END AS session_number,
                   COALESCE(ts.actual_start_at, a.scheduled_start_at, a.requested_start_at) AS session_date,
                   a.session_type, a.booking_type,
                   CASE WHEN ts.status='SCHEDULED' AND a.status='RESCHEDULED' THEN 'RESCHEDULED'
                        ELSE ts.status END AS status
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id = ts.appointment_id
            LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            WHERE a.customer_id = ?
            ORDER BY COALESCE(a.scheduled_start_at, a.requested_start_at) DESC
            """, customerId);
        List<Map<String, Object>> healers = jdbc.queryForList("""
            SELECT cah.id AS assignment_id, ce.id AS case_episode_id, ce.case_ref,
                   h.id AS healer_id, h.display_name, h.profile_photo_url,
                   h.professional_designation, h.approved_qualifications,
                   h.qualifications_verified, h.languages_supported, h.session_format,
                   h.active, cah.start_date, cah.end_date,
                   CASE
                       WHEN cah.status = 'COMPLETED'
                         OR ce.status = 'COMPLETED'
                         OR cah.end_date < current_date THEN 'COMPLETED'
                       WHEN cah.start_date > current_date THEN 'PENDING'
                       ELSE 'ACTIVE'
                   END AS status
            FROM auralife.case_assignment_history cah
            JOIN auralife.case_episodes ce ON ce.id = cah.case_episode_id
            JOIN auralife.healers h ON h.id = cah.healer_id
            WHERE ce.customer_id = ?
              AND cah.unassigned_at IS NULL
              AND cah.status IN ('PENDING', 'ACTIVE')
            ORDER BY cah.assigned_at DESC
            """, customerId);
        List<Map<String, Object>> documents = jdbc.queryForList("""
            SELECT d.id, d.title, d.category, d.description, d.document_date,
                   d.file_name, d.content_type, d.file_size, d.case_episode_id,
                   ce.case_ref, d.therapy_session_id, d.created_at
            FROM auralife.case_documents d
            LEFT JOIN auralife.case_episodes ce ON ce.id = d.case_episode_id
            WHERE d.customer_id = ? AND d.shared_with_customer = true
              AND d.archived_at IS NULL
              AND (d.approval_status='APPROVED' OR d.approval_status='DRAFT')
            ORDER BY d.created_at DESC
            """, customerId);
        List<Map<String, Object>> invoices = jdbc.queryForList("""
            SELECT i.id, i.invoice_number, i.case_episode_id,
                   COALESCE(ce.primary_ailment, ce.case_ref) AS case_name,
                   i.invoice_date, i.due_date, i.description, i.currency,
                   i.total_amount,
                   GREATEST(COALESCE((
                     SELECT sum(p.amount) FROM auralife.payments p
                     WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')
                   ),0) - COALESCE((
                     SELECT sum(r.amount) FROM auralife.refund_requests r
                     WHERE r.invoice_id=i.id AND r.status='COMPLETED'
                   ),0),0) AS paid_amount,
                   GREATEST(i.total_amount - COALESCE((
                     SELECT sum(p.amount) FROM auralife.payments p
                     WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')
                   ),0) + COALESCE((
                     SELECT sum(r.amount) FROM auralife.refund_requests r
                     WHERE r.invoice_id=i.id AND r.status='COMPLETED'
                   ),0),0) AS outstanding_amount,
                   CASE
                     WHEN i.status='CANCELLED' THEN 'CANCELLED'
                     WHEN COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)>0
                       AND COALESCE((SELECT sum(p.amount) FROM auralife.payments p WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                         - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)<=0 THEN 'REFUNDED'
                     WHEN COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0)>0 THEN 'PARTIALLY_REFUNDED'
                     WHEN EXISTS (SELECT 1 FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status IN ('PENDING_APPROVAL','PROCESSING')) THEN 'REFUND_PENDING'
                     WHEN i.due_date<current_date AND i.status IN ('UNPAID','PARTIALLY_PAID','OVERDUE') THEN 'OVERDUE'
                     ELSE i.status
                   END AS status,
                   i.created_at
            FROM auralife.invoices i
            LEFT JOIN auralife.case_episodes ce ON ce.id=i.case_episode_id
            WHERE i.customer_id = ?
            ORDER BY invoice_date DESC, created_at DESC
            """, customerId);
        List<Map<String, Object>> payments = jdbc.queryForList("""
            SELECT p.id,p.invoice_id,i.invoice_number,p.case_episode_id,p.amount,p.currency,
                   p.payment_method,p.status,p.payment_reference,p.receipt_number,p.paid_at,p.created_at
            FROM auralife.payments p
            LEFT JOIN auralife.invoices i ON i.id=p.invoice_id
            WHERE p.customer_id = ?
            ORDER BY COALESCE(p.paid_at,p.created_at) DESC
            """, customerId);
        List<Map<String,Object>> refunds=jdbc.queryForList("""
            SELECT r.id,r.payment_id,r.invoice_id,i.invoice_number,p.case_episode_id,
              r.amount,r.reason,r.status,r.refund_reference,r.requested_at,r.completed_at
            FROM auralife.refund_requests r JOIN auralife.payments p ON p.id=r.payment_id
            LEFT JOIN auralife.invoices i ON i.id=r.invoice_id
            WHERE p.customer_id=? ORDER BY r.requested_at DESC
            """,customerId);
        Map<String,Object> billingSummary=jdbc.queryForMap("""
            SELECT
              COALESCE((SELECT sum(total_amount) FROM auralife.invoices WHERE customer_id=? AND status<>'CANCELLED'),0) AS total_billed,
              COALESCE((SELECT sum(amount) FROM auralife.payments WHERE customer_id=? AND status IN ('PAID','REFUNDED')),0)
                - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r JOIN auralife.payments p ON p.id=r.payment_id WHERE p.customer_id=? AND r.status='COMPLETED'),0) AS total_paid,
              COALESCE((SELECT sum(amount) FROM auralife.refund_requests r JOIN auralife.payments p ON p.id=r.payment_id WHERE p.customer_id=? AND r.status='COMPLETED'),0) AS total_refunds,
              COALESCE((SELECT sum(amount) FROM auralife.payments WHERE customer_id=? AND status='PENDING'),0) AS pending_payments,
              COALESCE((
                SELECT sum(GREATEST(i.total_amount
                  - COALESCE((SELECT sum(p.amount) FROM auralife.payments p WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                  + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0))
                FROM auralife.invoices i WHERE i.customer_id=? AND i.status<>'CANCELLED'
              ),0) AS outstanding_balance,
              COALESCE((
                SELECT sum(GREATEST(i.total_amount
                  - COALESCE((SELECT sum(p.amount) FROM auralife.payments p WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                  + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0))
                FROM auralife.invoices i WHERE i.customer_id=? AND i.status<>'CANCELLED'
                  AND i.due_date<current_date
                  AND i.status IN ('UNPAID','PARTIALLY_PAID','OVERDUE','REFUND_PENDING','PARTIALLY_REFUNDED')
              ),0) AS overdue_payments
            """,customerId,customerId,customerId,customerId,customerId,customerId,customerId);
        List<Map<String,Object>> caseBilling=jdbc.queryForList("""
            SELECT ce.id AS case_episode_id,ce.case_ref,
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
            """,customerId);
        List<Map<String, Object>> notifications = jdbc.queryForList("""
            SELECT id, category, title, body, read_at, created_at
            FROM auralife.notifications
            WHERE user_id = ?
            ORDER BY created_at DESC
            LIMIT 50
            """, userId);
        List<Map<String, Object>> feedback = jdbc.queryForList("""
            SELECT id, case_episode_id, therapy_session_id, language,
                   message AS original_message, corrected_message,
                   COALESCE(corrected_message, message) AS message, submitted_at
            FROM auralife.customer_portal_feedback
            WHERE customer_id = ?
            ORDER BY submitted_at DESC
            """, customerId);
        List<Map<String, Object>> supportRequests = ownSupportRequests(customerId);
        List<Map<String, Object>> profileChangeRequests = ownProfileChangeRequests(customerId);

        Map<String, Object> dashboard = jdbc.queryForMap("""
            SELECT
              (SELECT count(*) FROM auralife.case_episodes
                WHERE customer_id = ? AND status = 'ACTIVE') AS active_cases,
              (SELECT count(*) FROM auralife.therapy_sessions ts
                JOIN auralife.appointments a ON a.id = ts.appointment_id
                WHERE a.customer_id = ? AND ts.status = 'COMPLETED') AS completed_sessions,
              (SELECT max(COALESCE(ts.actual_end_at, a.scheduled_start_at))
                FROM auralife.therapy_sessions ts
                JOIN auralife.appointments a ON a.id = ts.appointment_id
                WHERE a.customer_id = ? AND ts.status = 'COMPLETED') AS latest_session_at,
              (SELECT COALESCE(sum(hp.outstanding_balance), 0)
                FROM auralife.healing_plans hp
                WHERE hp.customer_id = ? AND hp.status <> 'CANCELLED') AS outstanding_balance,
              (SELECT count(*) FROM auralife.therapy_sessions ts
                JOIN auralife.appointments a ON a.id = ts.appointment_id
                WHERE a.customer_id = ? AND ts.status = 'COMPLETED'
                  AND NOT EXISTS (SELECT 1 FROM auralife.voice_feedback vf
                    WHERE vf.therapy_session_id = ts.id AND vf.customer_id = ?
                      AND vf.submitted_by_role = 'CUSTOMER' AND vf.deleted_at IS NULL)
                  AND NOT EXISTS (SELECT 1 FROM auralife.customer_portal_feedback f
                    WHERE f.therapy_session_id = ts.id AND f.customer_id = ?)) AS pending_feedback
            """, customerId, customerId, customerId, customerId, customerId, customerId, customerId);

        result.put("profile", profile);
        result.put("dashboard", dashboard);
        result.put("cases", cases);
        result.put("bookings", bookings);
        result.put("rescheduleRequests", rescheduleRequests);
        result.put("sessions", sessions);
        result.put("healers", healers);
        result.put("documents", documents);
        result.put("invoices", invoices);
        result.put("payments", payments);
        result.put("refunds", refunds);
        result.put("billingSummary", billingSummary);
        result.put("caseBilling", caseBilling);
        result.put("notifications", notifications);
        result.put("feedback", feedback);
        result.put("supportRequests", supportRequests);
        result.put("profileChangeRequests", profileChangeRequests);
        audit.record(userId, "CUSTOMER_PORTAL_OVERVIEW_VIEWED", "CUSTOMER_PORTAL", customerId,
            null, Map.of("sections", List.of("profile", "cases", "bookings", "sessions", "healers", "payments", "documents")),
            null, "SUCCESS", null, null, null);
        return result;
    }

    @Transactional(readOnly=true)
    public byte[] invoicePdf(UUID userId,UUID invoiceId) {
        UUID customerId=customerId(userId);
        return billingDocuments.invoicePdf(invoiceId,customerId);
    }

    @Transactional(readOnly=true)
    public byte[] receiptPdf(UUID userId,UUID paymentId) {
        UUID customerId=customerId(userId);
        return billingDocuments.receiptPdf(paymentId,customerId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> supportRequests(UUID userId) {
        return ownSupportRequests(customerId(userId));
    }

    @Transactional
    public Map<String, Object> createSupportRequest(UUID userId, CustomerPortalSupportRequest request) {
        UUID customerId = customerId(userId);
        if (request.appointmentId() != null && !ownsAppointment(customerId, request.appointmentId())) {
            throw notFound("BOOKING_NOT_FOUND", "The booking was not found.");
        }
        UUID requestId = UUID.randomUUID();
        String category = StringUtils.hasText(request.category())
            ? request.category().trim().toUpperCase(Locale.ROOT) : "GENERAL";
        jdbc.update("""
            INSERT INTO auralife.customer_support_requests
              (id, customer_id, appointment_id, category, subject, message)
            VALUES (?, ?, ?, ?, ?, ?)
            """, requestId, customerId, request.appointmentId(), category,
            request.subject().trim(), request.message().trim());
        audit.record(userId, "CUSTOMER_SUPPORT_REQUEST_CREATED", "CUSTOMER_SUPPORT_REQUEST", requestId,
            null, Map.of("category", category, "customerId", customerId), null,
            "SUCCESS", null, null, null);
        return supportRequest(requestId, customerId);
    }

    @Transactional
    public Map<String, Object> createProfileChangeRequest(UUID userId, CustomerProfileChangeRequest request) {
        UUID customerId = customerId(userId);
        Map<String, String> changes = validatedProfileChanges(request.changes());
        String serialized;
        try {
            serialized = objectMapper.writeValueAsString(changes);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Profile change request could not be serialized.", exception);
        }
        UUID requestId = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO auralife.customer_profile_change_requests
              (id, customer_id, proposed_changes, reason)
            VALUES (?, ?, ?::jsonb, ?)
            """, requestId, customerId, serialized, request.reason() == null ? null : request.reason().trim());
        audit.record(userId, "CUSTOMER_PROFILE_CHANGE_REQUESTED", "CUSTOMER_PROFILE_CHANGE_REQUEST",
            requestId, null, Map.of("fields", changes.keySet()), null, "SUCCESS", null, null, null);
        return profileChangeRequest(requestId, customerId);
    }

    @Transactional
    public Map<String, Object> submitFeedback(UUID userId, CustomerPortalFeedbackRequest request) {
        UUID customerId = customerId(userId);
        if (!request.consentAccepted()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FEEDBACK_CONSENT_REQUIRED",
                "Consent is required before submitting feedback.");
        }
        UUID caseId = request.caseEpisodeId();
        if (request.therapySessionId() != null) {
            List<Map<String, Object>> ownedSession = jdbc.queryForList("""
                SELECT a.case_episode_id, ts.status
                FROM auralife.therapy_sessions ts
                JOIN auralife.appointments a ON a.id = ts.appointment_id
                WHERE ts.id = ? AND a.customer_id = ?
                """, request.therapySessionId(), customerId);
            if (ownedSession.isEmpty()) throw notFound("SESSION_NOT_FOUND", "The session was not found.");
            Object sessionCaseId = ownedSession.get(0).get("case_episode_id");
            if (caseId != null && sessionCaseId != null && !caseId.toString().equals(sessionCaseId.toString())) {
                throw notFound("SESSION_NOT_FOUND", "The session was not found for this case.");
            }
            if (!"COMPLETED".equals(ownedSession.get(0).get("status"))) {
                throw new ApiException(HttpStatus.CONFLICT, "SESSION_NOT_COMPLETE",
                    "Session feedback can be submitted after the session is completed.");
            }
            if (sessionCaseId != null) caseId = UUID.fromString(sessionCaseId.toString());
        }
        if (caseId != null && !ownsCase(customerId, caseId)) {
            throw notFound("CASE_NOT_FOUND", "The case was not found.");
        }
        UUID feedbackId = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO auralife.customer_portal_feedback
              (id, customer_id, case_episode_id, therapy_session_id, language, message, consent_accepted_at)
            VALUES (?, ?, ?, ?, ?, ?, now())
            """, feedbackId, customerId, caseId, request.therapySessionId(),
            request.language(), request.message().trim());
        audit.record(userId, "CUSTOMER_FEEDBACK_SUBMITTED", "CUSTOMER_PORTAL_FEEDBACK", feedbackId,
            null, Map.of("language", request.language(), "sessionSpecific", request.therapySessionId() != null),
            null, "SUCCESS", null, null, null);
        return jdbc.queryForMap("""
            SELECT id, case_episode_id, therapy_session_id, language, message, submitted_at
            FROM auralife.customer_portal_feedback
            WHERE id = ? AND customer_id = ?
            """, feedbackId, customerId);
    }

    @Transactional
    public void markNotificationRead(UUID userId, UUID notificationId) {
        int updated = jdbc.update("""
            UPDATE auralife.notifications SET read_at = COALESCE(read_at, now())
            WHERE id = ? AND user_id = ?
            """, notificationId, userId);
        if (updated == 0) throw notFound("NOTIFICATION_NOT_FOUND", "Notification was not found.");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> adminSupportRequests(String status) {
        if (StringUtils.hasText(status)) {
            return jdbc.queryForList("""
                SELECT r.id, r.customer_id, c.full_name AS customer_name, r.appointment_id,
                       a.booking_reference, r.category, r.subject, r.message, r.status,
                       r.created_at, r.updated_at
                FROM auralife.customer_support_requests r
                JOIN auralife.customers c ON c.id = r.customer_id
                LEFT JOIN auralife.appointments a ON a.id = r.appointment_id
                WHERE r.status = ?
                ORDER BY r.created_at DESC
                """, status);
        }
        return jdbc.queryForList("""
            SELECT r.id, r.customer_id, c.full_name AS customer_name, r.appointment_id,
                   a.booking_reference, r.category, r.subject, r.message, r.status,
                   r.created_at, r.updated_at
            FROM auralife.customer_support_requests r
            JOIN auralife.customers c ON c.id = r.customer_id
            LEFT JOIN auralife.appointments a ON a.id = r.appointment_id
            ORDER BY r.created_at DESC
            """);
    }

    @Transactional
    public Map<String, Object> updateSupportStatus(
        UUID requestId, CustomerPortalRequestStatus request, UUID actorId
    ) {
        if (!Set.of("OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED").contains(request.status())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SUPPORT_STATUS_INVALID", "Choose a valid support status.");
        }
        int updated = jdbc.update("""
            UPDATE auralife.customer_support_requests
            SET status = ?, updated_at = now()
            WHERE id = ?
            """, request.status(), requestId);
        if (updated == 0) throw notFound("SUPPORT_REQUEST_NOT_FOUND", "Support request was not found.");
        audit.record(actorId, "CUSTOMER_SUPPORT_STATUS_UPDATED", "CUSTOMER_SUPPORT_REQUEST",
            requestId, null, Map.of("status", request.status()), null, "SUCCESS", null, null, null);
        return supportRequestForAdmin(requestId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> adminProfileChangeRequests(String status) {
        if (StringUtils.hasText(status)) {
            return jdbc.queryForList("""
                SELECT r.id, r.customer_id, c.full_name AS customer_name, r.proposed_changes::text AS proposed_changes,
                       r.reason, r.status, r.reviewed_by, r.reviewed_at, r.created_at
                FROM auralife.customer_profile_change_requests r
                JOIN auralife.customers c ON c.id = r.customer_id
                WHERE r.status = ?
                ORDER BY r.created_at DESC
                """, status);
        }
        return jdbc.queryForList("""
            SELECT r.id, r.customer_id, c.full_name AS customer_name, r.proposed_changes::text AS proposed_changes,
                   r.reason, r.status, r.reviewed_by, r.reviewed_at, r.created_at
            FROM auralife.customer_profile_change_requests r
            JOIN auralife.customers c ON c.id = r.customer_id
            ORDER BY r.created_at DESC
            """);
    }

    @Transactional
    public Map<String, Object> updateProfileChangeStatus(
        UUID requestId, CustomerPortalRequestStatus request, UUID actorId
    ) {
        if (!Set.of("APPROVED", "REJECTED", "PENDING").contains(request.status())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PROFILE_REQUEST_STATUS_INVALID",
                "Choose a valid profile request status.");
        }
        Map<String, Object> profileRequest = jdbc.query("""
            SELECT r.customer_id, r.status,
                   r.proposed_changes ->> 'fullName' AS full_name,
                   r.proposed_changes ->> 'phoneE164' AS phone_e164,
                   r.proposed_changes ->> 'email' AS email,
                   r.proposed_changes ->> 'dateOfBirth' AS date_of_birth,
                   r.proposed_changes ->> 'preferredLanguage' AS preferred_language,
                   r.proposed_changes ->> 'addressLine' AS address_line,
                   r.proposed_changes ->> 'area' AS area,
                   r.proposed_changes ->> 'city' AS city,
                   r.proposed_changes ->> 'state' AS state,
                   r.proposed_changes ->> 'postalCode' AS postal_code,
                   r.proposed_changes ->> 'country' AS country
            FROM auralife.customer_profile_change_requests r
            WHERE r.id = ?
            FOR UPDATE
            """, rs -> {
                if (!rs.next()) return null;
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("customer_id", rs.getObject("customer_id", UUID.class));
                row.put("status", rs.getString("status"));
                row.put("full_name", rs.getString("full_name"));
                row.put("phone_e164", rs.getString("phone_e164"));
                row.put("email", rs.getString("email"));
                row.put("date_of_birth", rs.getString("date_of_birth"));
                row.put("preferred_language", rs.getString("preferred_language"));
                row.put("address_line", rs.getString("address_line"));
                row.put("area", rs.getString("area"));
                row.put("city", rs.getString("city"));
                row.put("state", rs.getString("state"));
                row.put("postal_code", rs.getString("postal_code"));
                row.put("country", rs.getString("country"));
                return row;
            }, requestId);
        if (profileRequest == null) {
            throw notFound("PROFILE_REQUEST_NOT_FOUND", "Profile change request was not found.");
        }
        if (!"PENDING".equals(profileRequest.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "PROFILE_REQUEST_ALREADY_REVIEWED",
                "Only pending profile change requests can be reviewed.");
        }
        UUID customerId = (UUID) profileRequest.get("customer_id");
        if ("APPROVED".equals(request.status())) {
            applyProfileChanges(customerId, profileRequest);
        }
        int updated = jdbc.update("""
            UPDATE auralife.customer_profile_change_requests
            SET status = ?, reviewed_by = ?, reviewed_at = now(), updated_at = now()
            WHERE id = ? AND status = 'PENDING'
            """, request.status(), actorId, requestId);
        if (updated == 0) throw notFound("PROFILE_REQUEST_NOT_FOUND", "Profile change request was not found.");
        audit.record(actorId, "CUSTOMER_PROFILE_CHANGE_REVIEWED", "CUSTOMER_PROFILE_CHANGE_REQUEST",
            requestId, null, Map.of("status", request.status()), null, "SUCCESS", null, null, null);
        return profileChangeRequestForAdmin(requestId);
    }

    private List<Map<String, Object>> ownSupportRequests(UUID customerId) {
        return jdbc.queryForList("""
            SELECT r.id, r.appointment_id, a.booking_reference, r.category, r.subject,
                   r.message, r.status, r.created_at, r.updated_at
            FROM auralife.customer_support_requests r
            LEFT JOIN auralife.appointments a ON a.id = r.appointment_id
            WHERE r.customer_id = ?
            ORDER BY r.created_at DESC
            """, customerId);
    }

    private List<Map<String, Object>> ownProfileChangeRequests(UUID customerId) {
        return jdbc.queryForList("""
            SELECT id, proposed_changes::text AS proposed_changes, reason, status, created_at, updated_at
            FROM auralife.customer_profile_change_requests
            WHERE customer_id = ?
            ORDER BY created_at DESC
            """, customerId);
    }

    private Map<String, Object> supportRequest(UUID requestId, UUID customerId) {
        return jdbc.queryForMap("""
            SELECT id, appointment_id, category, subject, message, status, created_at, updated_at
            FROM auralife.customer_support_requests
            WHERE id = ? AND customer_id = ?
            """, requestId, customerId);
    }

    private Map<String, Object> profileChangeRequest(UUID requestId, UUID customerId) {
        return jdbc.queryForMap("""
            SELECT id, proposed_changes::text AS proposed_changes, reason, status, created_at, updated_at
            FROM auralife.customer_profile_change_requests
            WHERE id = ? AND customer_id = ?
            """, requestId, customerId);
    }

    private Map<String, Object> supportRequestForAdmin(UUID requestId) {
        return jdbc.queryForMap("""
            SELECT r.id, r.customer_id, c.full_name AS customer_name, r.appointment_id,
                   a.booking_reference, r.category, r.subject, r.message, r.status,
                   r.created_at, r.updated_at
            FROM auralife.customer_support_requests r
            JOIN auralife.customers c ON c.id = r.customer_id
            LEFT JOIN auralife.appointments a ON a.id = r.appointment_id
            WHERE r.id = ?
            """, requestId);
    }

    private Map<String, Object> profileChangeRequestForAdmin(UUID requestId) {
        return jdbc.queryForMap("""
            SELECT r.id, r.customer_id, c.full_name AS customer_name, r.proposed_changes::text AS proposed_changes,
                   r.reason, r.status, r.reviewed_by, r.reviewed_at, r.created_at
            FROM auralife.customer_profile_change_requests r
            JOIN auralife.customers c ON c.id = r.customer_id
            WHERE r.id = ?
            """, requestId);
    }

    private Map<String, String> validatedProfileChanges(Map<String, String> requested) {
        Map<String, String> changes = new LinkedHashMap<>();
        requested.forEach((field, value) -> {
            if (!PROFILE_FIELDS.contains(field)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "PROFILE_FIELD_NOT_SUPPORTED",
                    "One or more requested profile fields cannot be changed through the portal.");
            }
            if (!StringUtils.hasText(value)) return;
            String trimmed = value.trim();
            if (trimmed.length() > 300) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "PROFILE_VALUE_TOO_LONG",
                    "Profile change values must be 300 characters or fewer.");
            }
            if ("dateOfBirth".equals(field)) {
                try {
                    LocalDate.parse(trimmed);
                } catch (RuntimeException exception) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "PROFILE_DATE_INVALID",
                        "Date of birth must use YYYY-MM-DD.");
                }
            }
            if ("email".equals(field) && !trimmed.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "PROFILE_EMAIL_INVALID",
                    "Enter a valid email address.");
            }
            if ("phoneE164".equals(field) && !trimmed.matches("^\\+[1-9][0-9]{7,14}$")) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "PROFILE_PHONE_INVALID",
                    "Enter a valid phone number in international format.");
            }
            changes.put(field, trimmed);
        });
        if (changes.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PROFILE_CHANGES_REQUIRED",
                "Enter at least one profile change to request.");
        }
        return changes;
    }

    private void applyProfileChanges(UUID customerId, Map<String, Object> changes) {
        String phone = value(changes, "phone_e164");
        if (phone != null) {
            phone = PhoneNumberSupport.normalizeE164(phone);
            Integer duplicate = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.customers
                WHERE phone_e164 = ? AND id <> ?
                """, Integer.class, phone, customerId);
            if (duplicate != null && duplicate > 0) {
                throw new ApiException(HttpStatus.CONFLICT, "PHONE_ALREADY_REGISTERED",
                    "That mobile number is already associated with another customer.");
            }
        }
        String email = value(changes, "email");
        if (email != null) {
            String normalizedEmail = normalizeEmail(email);
            Integer duplicate = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.users u
                JOIN auralife.customers c ON c.user_id = u.id
                WHERE u.email_normalized = ? AND c.id <> ?
                """, Integer.class, normalizedEmail, customerId);
            if (duplicate != null && duplicate > 0) {
                throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_REGISTERED",
                    "That email address is already associated with another account.");
            }
            int accountUpdated = jdbc.update("""
                UPDATE auralife.users
                SET email = ?, email_normalized = ?, updated_at = now()
                WHERE id = (SELECT user_id FROM auralife.customers WHERE id = ?)
                """, email.trim(), normalizedEmail, customerId);
            if (accountUpdated == 0) {
                throw new ApiException(HttpStatus.CONFLICT, "CUSTOMER_ACCOUNT_REQUIRED",
                    "The customer account could not be updated.");
            }
        }
        String dateOfBirth = value(changes, "date_of_birth");
        jdbc.update("""
            UPDATE auralife.customers
            SET full_name = COALESCE(?, full_name),
                phone_e164 = COALESCE(?, phone_e164),
                date_of_birth = COALESCE(?::date, date_of_birth),
                preferred_language = COALESCE(?, preferred_language),
                updated_at = now()
            WHERE id = ?
            """, value(changes, "full_name"), phone, dateOfBirth,
            value(changes, "preferred_language"), customerId);

        String addressLine = value(changes, "address_line");
        String area = value(changes, "area");
        String city = value(changes, "city");
        String state = value(changes, "state");
        String postalCode = value(changes, "postal_code");
        String country = value(changes, "country");
        if (addressLine != null || area != null || city != null || state != null
            || postalCode != null || country != null) {
            int addressUpdated = jdbc.update("""
                UPDATE auralife.customer_addresses
                SET address_line = COALESCE(?, address_line), area = COALESCE(?, area),
                    city = COALESCE(?, city), state = COALESCE(?, state),
                    postal_code = COALESCE(?, postal_code), country = COALESCE(?, country),
                    updated_at = now()
                WHERE customer_id = ? AND is_primary = true
                """, addressLine, area, city, state, postalCode, country, customerId);
            if (addressUpdated == 0) {
                jdbc.update("""
                    INSERT INTO auralife.customer_addresses
                      (customer_id, address_line, area, city, state, postal_code, country, is_primary)
                    VALUES (?, ?, ?, ?, ?, ?, ?, true)
                    """, customerId, addressLine, area, city, state, postalCode, country);
            }
        }
    }

    private String value(Map<String, Object> values, String key) {
        Object value = values.get(key);
        return value == null ? null : value.toString();
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private UUID customerId(UUID userId) {
        Customer customer = customers.findByUserId(userId).orElseThrow(() ->
            new ApiException(HttpStatus.FORBIDDEN, "CUSTOMER_PROFILE_REQUIRED",
                "A customer account is required to access the portal."));
        return customer.getId();
    }

    private boolean ownsAppointment(UUID customerId, UUID appointmentId) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.appointments WHERE id = ? AND customer_id = ?
            """, Integer.class, appointmentId, customerId);
        return count != null && count > 0;
    }

    private boolean ownsCase(UUID customerId, UUID caseId) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.case_episodes WHERE id = ? AND customer_id = ?
            """, Integer.class, caseId, customerId);
        return count != null && count > 0;
    }

    private ApiException notFound(String code, String message) {
        return new ApiException(HttpStatus.NOT_FOUND, code, message);
    }
}
