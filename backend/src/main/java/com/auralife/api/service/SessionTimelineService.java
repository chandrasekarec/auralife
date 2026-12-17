package com.auralife.api.service;

import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.CustomerRepository;
import com.auralife.api.repository.HealerRepository;
import com.auralife.api.time.IndiaTime;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class SessionTimelineService {
    private final JdbcTemplate jdbc;
    private final CustomerRepository customers;
    private final HealerRepository healers;
    private final EncryptedHealerNoteService encryptedNotes;
    private final ObjectMapper mapper;
    private final ReportExportService reportExport;

    public SessionTimelineService(
        JdbcTemplate jdbc,
        CustomerRepository customers,
        HealerRepository healers,
        EncryptedHealerNoteService encryptedNotes,
        ObjectMapper mapper,
        ReportExportService reportExport
    ) {
        this.jdbc = jdbc;
        this.customers = customers;
        this.healers = healers;
        this.encryptedNotes = encryptedNotes;
        this.mapper = mapper;
        this.reportExport = reportExport;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> timeline(
        UUID caseId,
        UUID actorId,
        List<String> roles,
        int page,
        int size,
        String category,
        String status,
        LocalDate from,
        LocalDate to,
        Integer sessionNumber,
        String search
    ) {
        String role = role(roles);
        Map<String, Object> episode = episode(caseId);
        authorize(role, actorId, caseId, episode);
        List<Map<String, Object>> events = new ArrayList<>(allEvents(caseId, role));
        events = new ArrayList<>(filterEvents(
            events, category, status, from, to, sessionNumber, search
        ));
        if (!"ADMIN".equals(role)) {
            events.removeIf(event -> "PAYMENTS".equals(event.get("category")));
        }
        if ("CUSTOMER".equals(role)) {
            events = events.stream().map(this::customerSafeEvent).toList();
        }
        return page(events, page, size, episode);
    }

    @Transactional(readOnly = true)
    public byte[] reportPdf(
        UUID caseId,
        UUID actorId,
        List<String> roles,
        String locale
    ) {
        String role = role(roles);
        Map<String, Object> episode = episode(caseId);
        authorize(role, actorId, caseId, episode);
        List<Map<String, Object>> events = new ArrayList<>(allEvents(caseId, role));
        if (!"ADMIN".equals(role)) {
            events.removeIf(event -> "PAYMENTS".equals(event.get("category")));
        }
        if ("CUSTOMER".equals(role)) {
            events = events.stream().map(this::customerSafeEvent).toList();
        }
        String normalizedLocale = locale == null ? "en" : locale.toLowerCase(Locale.ROOT);
        if (!normalizedLocale.equals("en") && !normalizedLocale.equals("ta")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TIMELINE_LOCALE",
                "Timeline reports support English and Tamil.");
        }
        Map<String, Object> labels = reportLabels(normalizedLocale);
        List<ReportExportService.ReportColumn> columns = List.of(
            new ReportExportService.ReportColumn("date", text(labels.get("date")), true, false),
            new ReportExportService.ReportColumn("event", text(labels.get("event")), false, false),
            new ReportExportService.ReportColumn("session", text(labels.get("session")), false, false),
            new ReportExportService.ReportColumn("status", text(labels.get("status")), false, false),
            new ReportExportService.ReportColumn("healer", text(labels.get("healer")), false, false),
            new ReportExportService.ReportColumn("description", text(labels.get("description")), false, false),
            new ReportExportService.ReportColumn("booking", text(labels.get("booking")), false, false),
            new ReportExportService.ReportColumn("amount", text(labels.get("amount")), false, true),
            new ReportExportService.ReportColumn("receipt", text(labels.get("receipt")), false, false)
        );
        List<Map<String, Object>> rows = events.stream()
            .map(event -> reportRow(event, normalizedLocale))
            .toList();
        Map<String, Object> summary = reportSummary(episode, actorId, role, normalizedLocale);
        ReportExportService.ReportDocument document = new ReportExportService.ReportDocument(
            text(labels.get("title")),
            columns,
            rows,
            Map.of("episodeId", episode.get("caseId"), "locale", normalizedLocale),
            summary,
            OffsetDateTime.now(IndiaTime.ZONE)
        );
        return reportExport.export(document, "PDF").bytes();
    }

    private List<Map<String, Object>> allEvents(UUID caseId, String role) {
        List<Map<String, Object>> events = new ArrayList<>();
        events.addAll(caseEvents(caseId));
        events.addAll(assignmentEvents(caseId));
        events.addAll(bookingEvents(caseId));
        events.addAll(sessionEvents(caseId, role));
        events.addAll(progressEvents(caseId, role));
        events.addAll(paymentEvents(caseId));
        events.addAll(followUpEvents(caseId, role));
        events.addAll(finalAssessmentEvents(caseId));
        events.addAll(manualTimelineEvents(caseId));
        return dedupe(events);
    }

    private List<Map<String, Object>> caseEvents(UUID caseId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT ce.id, ce.case_ref, ce.title, ce.status, ce.created_at, ce.start_date,
                   ce.completion_date, ce.primary_wellness_concern, ce.primary_ailment,
                   ce.healer_id, h.display_name AS healer_name, c.id AS customer_id,
                   c.full_name AS customer_name
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id = ce.customer_id
            LEFT JOIN auralife.healers h ON h.id = ce.healer_id
            WHERE ce.id = ?
            """, caseId);
        List<Map<String, Object>> events = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> details = details(
                "caseId", row.get("id"), "caseRef", row.get("case_ref"),
                "title", row.get("title"), "caseStatus", row.get("status"),
                "startDate", row.get("start_date"), "completionDate", row.get("completion_date"),
                "primaryConcern", first(row.get("primary_wellness_concern"), row.get("primary_ailment")),
                "customerId", row.get("customer_id"), "customerName", row.get("customer_name"),
                "healerId", row.get("healer_id"), "healerName", row.get("healer_name")
            );
            events.add(event(
                "case-created-" + caseId,
                "case:" + caseId + ":created",
                "CASE",
                "CASE_CREATED",
                "Case created",
                "Healing case " + text(row.get("case_ref")) + " was created.",
                offset(row.get("created_at")),
                text(row.get("status")),
                null,
                row.get("healer_id"),
                row.get("healer_name"),
                null,
                null,
                details,
                true
            ));
        }
        List<Map<String, Object>> history = jdbc.queryForList("""
            SELECT id, from_status, to_status, changed_at
            FROM auralife.case_status_history
            WHERE case_episode_id = ?
            ORDER BY changed_at
            """, caseId);
        for (Map<String, Object> row : history) {
            String toStatus = text(row.get("to_status"));
            boolean closed = "COMPLETED".equals(toStatus) || "CLOSED".equals(toStatus);
            events.add(event(
                "case-status-" + row.get("id"),
                "case:" + caseId + ":status:" + row.get("id"),
                "CASE",
                closed ? "CASE_CLOSED" : "CASE_STATUS_CHANGED",
                closed ? "Case completed" : "Case status changed",
                text(row.get("from_status")) + " to " + toStatus,
                offset(row.get("changed_at")),
                toStatus,
                null,
                null,
                null,
                null,
                null,
                details("fromStatus", row.get("from_status"), "toStatus", toStatus),
                closed
            ));
        }
        return events;
    }

    private List<Map<String, Object>> assignmentEvents(UUID caseId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT cah.id, cah.healer_id, h.display_name, cah.assigned_at, cah.unassigned_at,
                   cah.status, cah.reason, cah.reassigned_from_assignment_id
            FROM auralife.case_assignment_history cah
            JOIN auralife.healers h ON h.id = cah.healer_id
            WHERE cah.case_episode_id = ?
            ORDER BY cah.assigned_at
            """, caseId);
        List<Map<String, Object>> events = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String status = text(row.get("status"));
            boolean reassigned = row.get("reassigned_from_assignment_id") != null
                || "REASSIGNED".equals(status);
            events.add(event(
                "assignment-" + row.get("id"),
                "case:" + caseId + ":assignment:" + row.get("id"),
                "HEALER",
                reassigned ? "HEALER_REASSIGNED" : "HEALER_ASSIGNED",
                reassigned ? "Healer reassigned" : "Healer assigned",
                text(row.get("display_name")) + (StringUtils.hasText(text(row.get("reason")))
                    ? " · " + text(row.get("reason")) : ""),
                offset(row.get("assigned_at")),
                status,
                null,
                row.get("healer_id"),
                row.get("display_name"),
                null,
                null,
                details(
                    "assignmentId", row.get("id"), "assignmentStatus", status,
                    "assignedAt", row.get("assigned_at"), "unassignedAt", row.get("unassigned_at"),
                    "reason", row.get("reason"), "reassignedFrom", row.get("reassigned_from_assignment_id")
                ),
                reassigned
            ));
        }
        return events;
    }

    private List<Map<String, Object>> bookingEvents(UUID caseId) {
        List<Map<String, Object>> appointments = jdbc.queryForList("""
            SELECT a.id, a.booking_reference, a.created_at, a.requested_start_at,
                   a.scheduled_start_at, a.scheduled_end_at, a.session_type, a.status,
                   a.healer_id, h.display_name AS healer_name
            FROM auralife.appointments a
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            WHERE a.case_episode_id = ?
            ORDER BY a.created_at
            """, caseId);
        Map<UUID, Map<String, Object>> byId = new LinkedHashMap<>();
        appointments.forEach(row -> byId.put((UUID) row.get("id"), row));
        List<Map<String, Object>> events = new ArrayList<>();
        for (Map<String, Object> row : appointments) {
            events.add(event(
                "booking-created-" + row.get("id"),
                "booking:" + row.get("id") + ":created",
                "BOOKINGS",
                "BOOKING_CREATED",
                "Booking created",
                "Booking " + text(row.get("booking_reference")) + " was created.",
                offset(row.get("created_at")),
                text(row.get("status")),
                null,
                row.get("healer_id"),
                row.get("healer_name"),
                row.get("booking_reference"),
                row.get("id"),
                bookingDetails(row),
                false
            ));
        }
        List<Map<String, Object>> history = jdbc.queryForList("""
            SELECT ash.id, ash.appointment_id, ash.previous_status, ash.new_status, ash.changed_at
            FROM auralife.appointment_status_history ash
            JOIN auralife.appointments a ON a.id = ash.appointment_id
            WHERE a.case_episode_id = ?
            ORDER BY ash.changed_at
            """, caseId);
        for (Map<String, Object> row : history) {
            String status = text(row.get("new_status"));
            if ("RESCHEDULED".equals(status)) continue;
            Map<String, Object> appointment = byId.get(row.get("appointment_id"));
            events.add(event(
                "booking-status-" + row.get("id"),
                "booking:" + row.get("appointment_id") + ":status:" + row.get("id"),
                "BOOKINGS",
                bookingEventType(status),
                bookingTitle(status),
                "Booking status changed from " + text(row.get("previous_status")) + " to " + status + ".",
                offset(row.get("changed_at")),
                status,
                null,
                appointment == null ? null : appointment.get("healer_id"),
                appointment == null ? null : appointment.get("healer_name"),
                appointment == null ? null : appointment.get("booking_reference"),
                row.get("appointment_id"),
                appointment == null ? Map.of() : bookingDetails(appointment),
                "COMPLETED".equals(status) || "CANCELLED".equals(status)
            ));
        }
        List<Map<String, Object>> scheduleHistory = jdbc.queryForList("""
            SELECT sch.id, sch.appointment_id, sch.previous_start_at, sch.previous_end_at,
                   sch.previous_healer_id, sch.new_start_at, sch.new_end_at, sch.new_healer_id,
                   sch.reason, sch.changed_at,
                   ph.display_name AS previous_healer_name,
                   nh.display_name AS new_healer_name
            FROM auralife.appointment_schedule_change_history sch
            JOIN auralife.appointments a ON a.id = sch.appointment_id
            LEFT JOIN auralife.healers ph ON ph.id = sch.previous_healer_id
            LEFT JOIN auralife.healers nh ON nh.id = sch.new_healer_id
            WHERE a.case_episode_id = ?
            ORDER BY sch.changed_at
            """, caseId);
        for (Map<String, Object> row : scheduleHistory) {
            Map<String, Object> appointment = byId.get(row.get("appointment_id"));
            OffsetDateTime changedAt = offset(row.get("changed_at"));
            events.add(event(
                "booking-reschedule-" + row.get("id"),
                "booking:" + row.get("appointment_id") + ":rescheduled:" + referenceTime(changedAt),
                "BOOKINGS",
                "BOOKING_RESCHEDULED",
                "Booking rescheduled",
                text(row.get("reason")),
                changedAt,
                "RESCHEDULED",
                null,
                row.get("new_healer_id"),
                row.get("new_healer_name"),
                appointment == null ? null : appointment.get("booking_reference"),
                row.get("appointment_id"),
                details(
                    "previousStartAt", row.get("previous_start_at"),
                    "previousEndAt", row.get("previous_end_at"),
                    "previousHealer", row.get("previous_healer_name"),
                    "newStartAt", row.get("new_start_at"),
                    "newEndAt", row.get("new_end_at"),
                    "newHealer", row.get("new_healer_name"),
                    "reason", row.get("reason")
                ),
                false
            ));
        }
        return events;
    }

    private List<Map<String, Object>> sessionEvents(UUID caseId, String role) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT ts.id, ts.status, ts.actual_start_at, ts.actual_end_at, ts.created_at,
                   ts.updated_at, ts.session_number, a.id AS appointment_id,
                   a.booking_reference, a.scheduled_start_at, a.scheduled_end_at,
                   a.session_type, a.healer_id, h.display_name AS healer_name,
                   sr.customer_feedback, sr.healer_observations, sr.outcome,
                   sr.follow_up_recommendations, sr.submitted_at,
                   hse.status AS entry_status,
                   EXISTS (
                     SELECT 1 FROM auralife.maintenance_package_sessions mps
                     WHERE mps.therapy_session_id = ts.id
                   ) AS is_maintenance
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id = ts.appointment_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            LEFT JOIN auralife.session_reports sr ON sr.therapy_session_id = ts.id
            LEFT JOIN auralife.healer_session_entries hse ON hse.therapy_session_id = ts.id
            WHERE a.case_episode_id = ?
            ORDER BY COALESCE(a.scheduled_start_at, a.requested_start_at), ts.created_at
            """, caseId);
        List<Map<String, Object>> events = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Integer sessionNumber = number(row.get("session_number"));
            String sessionStatus = text(row.get("status"));
            boolean completed = "COMPLETED".equals(sessionStatus);
            boolean awaitingProgress = completed && !"COMPLETED".equals(text(row.get("entry_status")));
            OffsetDateTime eventAt = offset(row.get("actual_start_at"));
            if (eventAt == null) eventAt = offset(row.get("scheduled_start_at"));
            if (eventAt == null) eventAt = offset(row.get("created_at"));
            List<Map<String, Object>> documents = jdbc.queryForList("""
                SELECT id, file_name, content_type, created_at
                FROM auralife.case_documents
                WHERE therapy_session_id = ?
                  AND (? <> 'CUSTOMER' OR shared_with_customer = true)
                ORDER BY created_at
                """, row.get("id"), role);
            Map<String, Object> details = details(
                "sessionId", row.get("id"), "appointmentId", row.get("appointment_id"),
                "bookingReference", row.get("booking_reference"), "sessionNumber", sessionNumber,
                "sessionStatus", sessionStatus, "scheduledStartAt", row.get("scheduled_start_at"),
                "scheduledEndAt", row.get("scheduled_end_at"),
                "actualStartAt", row.get("actual_start_at"), "actualEndAt", row.get("actual_end_at"),
                "sessionType", row.get("session_type"), "healerId", row.get("healer_id"),
                "healerName", row.get("healer_name"), "isMaintenance", row.get("is_maintenance"),
                "completionConfirmed", completed,
                "customerFeedback", row.get("customer_feedback"),
                "healerNotes", row.get("healer_observations"),
                "outcome", row.get("outcome"),
                "followUpRecommendations", row.get("follow_up_recommendations"),
                "entryStatus", row.get("entry_status"),
                "relatedDocuments", documents
            );
            events.add(event(
                "session-" + row.get("id"),
                "session:" + row.get("id") + ":activity",
                "SESSIONS",
                "SESSION_ACTIVITY",
                "Session " + (sessionNumber == null ? "" : "#" + sessionNumber),
                completed ? "Healing session completed." : "Healing session activity.",
                eventAt,
                awaitingProgress ? "AWAITING_PROGRESS_ENTRY" : sessionStatus,
                sessionNumber,
                row.get("healer_id"),
                row.get("healer_name"),
                row.get("booking_reference"),
                row.get("appointment_id"),
                details,
                completed
            ));
            if (completed) {
                OffsetDateTime completedAt = offset(row.get("actual_end_at"));
                if (completedAt == null) completedAt = offset(row.get("updated_at"));
                events.add(event(
                    "session-completed-" + row.get("id"),
                    "session:" + row.get("id") + ":completed",
                    "SESSIONS",
                    "SESSION_COMPLETION_CONFIRMED",
                    "Session completion confirmed",
                    "The session was completed and recorded.",
                    completedAt,
                    "COMPLETED",
                    sessionNumber,
                    row.get("healer_id"),
                    row.get("healer_name"),
                    row.get("booking_reference"),
                    row.get("appointment_id"),
                    details,
                    true
                ));
            }
        }
        return events;
    }

    private List<Map<String, Object>> progressEvents(UUID caseId, String role) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT cn.id, cn.entry_type, cn.content, cn.recorded_at, cn.therapy_session_id,
                   cn.shared_with_customer, cn.approval_status, cn.progress_payload::text,
                   ts.session_number, u.email AS author
            FROM auralife.case_notes cn
            LEFT JOIN auralife.therapy_sessions ts ON ts.id = cn.therapy_session_id
            LEFT JOIN auralife.users u ON u.id = cn.author_id
            WHERE cn.case_episode_id = ? AND cn.is_current = true
            ORDER BY cn.recorded_at
            """, caseId);
        List<Map<String, Object>> events = new ArrayList<>();
        Map<String, Object> previousPayload = null;
        for (Map<String, Object> row : rows) {
            String entryType = text(row.get("entry_type"));
            Map<String, Object> payload = parsePayload(text(row.get("progress_payload")));
            String eventType = switch (entryType) {
                case "BASELINE" -> "BASELINE_ASSESSMENT";
                case "SESSION_UPDATE" -> "PROGRESS_ASSESSMENT";
                case "CUSTOMER_FEEDBACK" -> "CUSTOMER_FEEDBACK";
                default -> "PROGRESS_UPDATE";
            };
            Map<String, Object> details = details(
                "entryId", row.get("id"), "entryType", entryType,
                "therapySessionId", row.get("therapy_session_id"),
                "sessionNumber", row.get("session_number"),
                "sharedWithCustomer", row.get("shared_with_customer"),
                "approvalStatus", row.get("approval_status"),
                "author", row.get("author"), "content", row.get("content"),
                "progressPayload", payload,
                "previousAssessment", previousPayload
            );
            events.add(event(
                "progress-" + row.get("id"),
                "progress:" + row.get("id"),
                "PROGRESS",
                eventType,
                switch (entryType) {
                    case "BASELINE" -> "Baseline assessment";
                    case "SESSION_UPDATE" -> "Progress assessment";
                    case "CUSTOMER_FEEDBACK" -> "Customer feedback";
                    default -> "Progress update";
                },
                text(row.get("content")),
                offset(row.get("recorded_at")),
                text(row.get("approval_status")),
                number(row.get("session_number")),
                null,
                null,
                null,
                null,
                details,
                "BASELINE".equals(entryType) || "SESSION_UPDATE".equals(entryType)
            ));
            if ("BASELINE".equals(entryType) || "SESSION_UPDATE".equals(entryType)) {
                previousPayload = payload;
            }
        }
        return events;
    }

    private List<Map<String, Object>> paymentEvents(UUID caseId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT py.id, py.appointment_id, py.amount, py.currency, py.status, py.paid_at,
                   py.created_at, py.payment_reference, py.receipt_number
            FROM auralife.payments py
            WHERE py.case_episode_id = ?
               OR py.appointment_id IN (
                    SELECT id FROM auralife.appointments WHERE case_episode_id = ?
               )
            ORDER BY COALESCE(py.paid_at, py.created_at)
            """, caseId, caseId);
        List<Map<String, Object>> events = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String status = text(row.get("status"));
            OffsetDateTime eventAt = offset(row.get("paid_at"));
            if (eventAt == null) eventAt = offset(row.get("created_at"));
            events.add(event(
                "payment-" + row.get("id"),
                "payment:" + row.get("id"),
                "PAYMENTS",
                "PAID".equals(status) ? "PAYMENT_CONFIRMED" : "PAYMENT_RECORDED",
                "PAID".equals(status) ? "Payment confirmed" : "Payment recorded",
                text(row.get("currency")) + " " + text(row.get("amount")),
                eventAt,
                status,
                null,
                null,
                null,
                null,
                row.get("appointment_id"),
                details(
                    "paymentId", row.get("id"), "amount", row.get("amount"),
                    "currency", row.get("currency"), "paymentStatus", status,
                    "paidAt", row.get("paid_at"), "paymentReference", row.get("payment_reference"),
                    "receiptNumber", row.get("receipt_number")
                ),
                "PAID".equals(status)
            ));
        }
        return events;
    }

    private List<Map<String, Object>> followUpEvents(UUID caseId, String role) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT f.id, f.follow_up_date, f.status, f.created_at, f.completed_at,
                   f.encrypted_payload, h.display_name AS healer_name
            FROM auralife.healer_follow_ups f
            LEFT JOIN auralife.healers h ON h.user_id = f.healer_user_id
            WHERE f.case_episode_id = ?
            ORDER BY f.follow_up_date, f.created_at
            """, caseId);
        List<Map<String, Object>> events = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> payload = Map.of();
            if (!"CUSTOMER".equals(role)) {
                payload = encryptedNotes.decrypt((byte[]) row.get("encrypted_payload"));
            }
            OffsetDateTime eventAt = offset(row.get("completed_at"));
            if (eventAt == null) eventAt = offset(row.get("created_at"));
            events.add(event(
                "follow-up-" + row.get("id"),
                "follow-up:" + row.get("id"),
                "FOLLOW_UPS",
                "FOLLOW_UP",
                "Follow-up",
                "Follow-up " + text(row.get("status")).toLowerCase(Locale.ROOT),
                eventAt,
                text(row.get("status")),
                null,
                null,
                row.get("healer_name"),
                null,
                null,
                details(
                    "followUpId", row.get("id"), "followUpDate", row.get("follow_up_date"),
                    "status", row.get("status"), "createdAt", row.get("created_at"),
                    "completedAt", row.get("completed_at"),
                    "customerFeedback", payload.get("customerFeedback"),
                    "nextSessionRecommendations", payload.get("nextSessionRecommendations"),
                    "notes", payload.get("notes")
                ),
                false
            ));
        }
        return events;
    }

    private List<Map<String, Object>> finalAssessmentEvents(UUID caseId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT hc.id, hc.checkpoint_type, hc.scheduled_date, hc.actual_review_date,
                   hc.customer_feedback, hc.healer_observations, hc.progress_summary,
                   hc.review_status, hc.next_recommended_action, hc.created_at, hc.updated_at
            FROM auralife.healing_checkpoints hc
            WHERE hc.case_episode_id = ? AND hc.checkpoint_type = 'FINAL_REVIEW'
            ORDER BY hc.scheduled_date, hc.created_at
            """, caseId);
        List<Map<String, Object>> events = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            OffsetDateTime eventAt = offset(row.get("actual_review_date"));
            if (eventAt == null) eventAt = offset(row.get("scheduled_date"));
            events.add(event(
                "final-assessment-" + row.get("id"),
                "final-assessment:" + row.get("id"),
                "FINAL_ASSESSMENT",
                "FINAL_ASSESSMENT",
                "Final assessment",
                "Final review " + text(row.get("review_status")).toLowerCase(Locale.ROOT),
                eventAt,
                text(row.get("review_status")),
                null,
                null,
                null,
                null,
                null,
                details(
                    "checkpointId", row.get("id"), "scheduledDate", row.get("scheduled_date"),
                    "actualReviewDate", row.get("actual_review_date"),
                    "customerFeedback", row.get("customer_feedback"),
                    "healerObservations", row.get("healer_observations"),
                    "progressSummary", row.get("progress_summary"),
                    "nextRecommendedAction", row.get("next_recommended_action")
                ),
                "COMPLETED".equals(text(row.get("review_status")))
            ));
        }
        return events;
    }

    private List<Map<String, Object>> manualTimelineEvents(UUID caseId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT id, event_type, title, description, event_at, metadata,
                   event_reference, source_type, source_id
            FROM auralife.case_timeline
            WHERE case_episode_id = ?
            ORDER BY event_at
            """, caseId);
        List<Map<String, Object>> events = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String eventType = text(row.get("event_type"));
            if (List.of("CASE_CREATED", "HEALER_ASSIGNED", "HEALER_REMOVED",
                "STATUS_CHANGED", "PROGRESS_UPDATE", "SESSION_COMPLETED").contains(eventType)) {
                continue;
            }
            String eventReference = text(row.get("event_reference"));
            if (!StringUtils.hasText(eventReference)) eventReference = "timeline:" + row.get("id");
            events.add(event(
                text(row.get("id")),
                eventReference,
                manualCategory(eventType),
                eventType,
                text(row.get("title")),
                text(row.get("description")),
                offset(row.get("event_at")),
                eventType,
                null,
                null,
                null,
                null,
                null,
                details(
                    "sourceType", row.get("source_type"), "sourceId", row.get("source_id"),
                    "metadata", parsePayload(text(row.get("metadata")))
                ),
                false
            ));
        }
        return events;
    }

    private List<Map<String, Object>> dedupe(List<Map<String, Object>> events) {
        Map<String, Map<String, Object>> byReference = new LinkedHashMap<>();
        events.stream()
            .sorted(Comparator.comparing(SessionTimelineService::eventAt))
            .forEach(event -> byReference.put(text(event.get("eventReference")), event));
        return byReference.values().stream()
            .sorted(Comparator.comparing(SessionTimelineService::eventAt).reversed())
            .toList();
    }

    private List<Map<String, Object>> filterEvents(
        List<Map<String, Object>> events,
        String category,
        String status,
        LocalDate from,
        LocalDate to,
        Integer sessionNumber,
        String search
    ) {
        String categoryFilter = category == null ? "ALL" : category.toUpperCase(Locale.ROOT);
        String statusFilter = status == null ? "" : status.toUpperCase(Locale.ROOT);
        String searchFilter = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        OffsetDateTime fromAt = from == null ? null :
            from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime toAt = to == null ? null :
            to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime now = OffsetDateTime.now(IndiaTime.ZONE);
        return events.stream().filter(event -> {
            if (!"ALL".equals(categoryFilter)) {
                String eventCategory = text(event.get("category"));
                boolean matches = switch (categoryFilter) {
                    case "SESSIONS" -> "SESSIONS".equals(eventCategory);
                    case "BOOKINGS" -> "BOOKINGS".equals(eventCategory);
                    case "PROGRESS" -> "PROGRESS".equals(eventCategory);
                    case "PAYMENTS" -> "PAYMENTS".equals(eventCategory);
                    case "FOLLOW_UPS" -> "FOLLOW_UPS".equals(eventCategory);
                    case "COMPLETED" -> "COMPLETED".equals(text(event.get("status")))
                        || Boolean.TRUE.equals(event.get("importantMilestone"));
                    case "UPCOMING" -> isUpcoming(event, now);
                    case "CANCELLED_RESCHEDULED" -> List.of("CANCELLED", "RESCHEDULED", "NO_SHOW")
                        .contains(text(event.get("status")));
                    default -> true;
                };
                if (!matches) return false;
            }
            if (StringUtils.hasText(statusFilter)
                && !statusFilter.equals(text(event.get("status")).toUpperCase(Locale.ROOT))) return false;
            OffsetDateTime eventAt = eventAt(event);
            if (fromAt != null && eventAt.isBefore(fromAt)) return false;
            if (toAt != null && !eventAt.isBefore(toAt)) return false;
            if (sessionNumber != null && !sessionNumber.equals(number(event.get("sessionNumber")))) return false;
            if (StringUtils.hasText(searchFilter)
                && !event.toString().toLowerCase(Locale.ROOT).contains(searchFilter)) return false;
            return true;
        }).toList();
    }

    private Map<String, Object> page(
        List<Map<String, Object>> events,
        int page,
        int size,
        Map<String, Object> episode
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(100, size));
        int from = safePage * safeSize;
        int to = Math.min(events.size(), from + safeSize);
        List<Map<String, Object>> content = from >= events.size()
            ? List.of() : events.subList(from, to);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("episode", episode);
        response.put("content", content);
        response.put("page", safePage);
        response.put("size", safeSize);
        response.put("totalElements", events.size());
        response.put("totalPages", (events.size() + safeSize - 1) / safeSize);
        return response;
    }

    private Map<String, Object> episode(UUID caseId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT ce.id, ce.customer_id, c.full_name AS customer_name,
                   ce.case_ref, ce.title, ce.status, ce.start_date, ce.completion_date,
                   ce.healer_id, h.display_name AS healer_name,
                   COALESCE(ce.primary_wellness_concern, ce.primary_ailment) AS primary_concern,
                   ce.preferred_session_format, ce.preferred_language,
                   COALESCE(pt.title, p.slug) AS healing_service
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id = ce.customer_id
            LEFT JOIN auralife.healers h ON h.id = ce.healer_id
            LEFT JOIN auralife.programs p ON p.id = ce.program_id
            LEFT JOIN auralife.program_translations pt
              ON pt.program_id = p.id AND pt.locale = 'en'
            WHERE ce.id = ?
            """, caseId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", "The case was not found.");
        }
        Map<String, Object> row = rows.get(0);
        return details(
            "caseId", row.get("id"), "customerId", row.get("customer_id"),
            "customerName", row.get("customer_name"), "caseRef", row.get("case_ref"),
            "title", row.get("title"), "status", row.get("status"),
            "startDate", row.get("start_date"), "completionDate", row.get("completion_date"),
            "healerId", row.get("healer_id"), "healerName", row.get("healer_name"),
            "primaryConcern", row.get("primary_concern"),
            "preferredSessionFormat", row.get("preferred_session_format"),
            "preferredLanguage", row.get("preferred_language"),
            "healingService", row.get("healing_service")
        );
    }

    private void authorize(String role, UUID actorId, UUID caseId, Map<String, Object> episode) {
        if ("ADMIN".equals(role) || "LEAD_PRACTITIONER".equals(role)) return;
        if ("HEALER".equals(role)) {
            UUID healerId = healers.findByUserId(actorId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                    "HEALER_PROFILE_NOT_FOUND", "No healer profile is linked to this login."))
                .getId();
            Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.case_episodes ce
                WHERE ce.id = ?
                  AND (
                    ce.healer_id = ?
                    OR EXISTS (
                      SELECT 1 FROM auralife.case_assignment_history cah
                      WHERE cah.case_episode_id = ce.id
                        AND cah.healer_id = ?
                        AND cah.unassigned_at IS NULL
                    )
                  )
                """, Integer.class, caseId, healerId, healerId);
            if (count == null || count == 0) {
                throw new ApiException(HttpStatus.FORBIDDEN, "CASE_NOT_ASSIGNED",
                    "This case is not assigned to this healer.");
            }
            return;
        }
        if ("CUSTOMER".equals(role)) {
            UUID customerId = customers.findByUserId(actorId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                    "CUSTOMER_PROFILE_NOT_FOUND", "No customer profile is linked to this login."))
                .getId();
            if (!customerId.equals(episode.get("customerId"))) {
                throw new ApiException(HttpStatus.FORBIDDEN, "CASE_NOT_OWNED",
                    "This case does not belong to the authenticated customer.");
            }
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "TIMELINE_ACCESS_DENIED",
            "This account cannot access session timelines.");
    }

    private String role(List<String> roles) {
        if (roles == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "TIMELINE_ACCESS_DENIED",
                "This account cannot access session timelines.");
        }
        if (roles.contains("ADMIN")) return "ADMIN";
        if (roles.contains("LEAD_PRACTITIONER")) return "LEAD_PRACTITIONER";
        if (roles.contains("HEALER")) return "HEALER";
        if (roles.contains("CUSTOMER")) return "CUSTOMER";
        throw new ApiException(HttpStatus.FORBIDDEN, "TIMELINE_ACCESS_DENIED",
            "This account cannot access session timelines.");
    }

    private Map<String, Object> customerSafeEvent(Map<String, Object> event) {
        Map<String, Object> safe = new LinkedHashMap<>(event);
        Map<String, Object> details = new LinkedHashMap<>(details(event.get("details")));
        details.remove("healerNotes");
        details.remove("practitionerObservations");
        details.remove("healerObservations");
        details.remove("followUpRequirements");
        details.remove("assessmentMethodology");
        details.remove("supportingDocumentIds");
        details.remove("notes");
        details.remove("nextSessionRecommendations");
        details.remove("progressSummary");
        details.remove("nextRecommendedAction");
        Object payloadObject = details.get("progressPayload");
        if (payloadObject instanceof Map<?, ?> raw) {
            Map<String, Object> payload = new LinkedHashMap<>();
            raw.forEach((key, value) -> payload.put(text(key), value));
            details.put("progressPayload", customerSafePayload(payload));
        }
        safe.put("details", details);
        safe.put("description", "Customer-facing timeline update.");
        return safe;
    }

    private Map<String, Object> customerSafePayload(Map<String, Object> payload) {
        Map<String, Object> safe = new LinkedHashMap<>(payload);
        List<String> visible = stringList(payload.get("customerVisibleMetrics"));
        if (!visible.contains("customerReportedExperience")) safe.remove("customerReportedExperience");
        if (!visible.contains("symptomChanges")) safe.remove("symptomChanges");
        if (!visible.contains("customerFeedback")) safe.remove("customerFeedback");
        if (!visible.contains("practitionerObservations")) safe.remove("practitionerObservations");
        if (!visible.contains("followUpRequirements")) safe.remove("followUpRequirements");
        if (!visible.contains("assessmentMethodology")) safe.remove("assessmentMethodology");
        if (!visible.contains("measurements")) safe.remove("measurements");
        safe.remove("supportingDocumentIds");
        safe.remove("practitionerObservations");
        return safe;
    }

    private Map<String, Object> reportSummary(
        Map<String, Object> episode,
        UUID actorId,
        String role,
        String locale
    ) {
        Map<String, Object> labels = reportLabels(locale);
        String actor = jdbc.queryForList(
            "SELECT email FROM auralife.users WHERE id = ?", actorId
        ).stream().findFirst().map(row -> text(row.get("email"))).orElse("Authenticated account");
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put(text(labels.get("customer")), episode.get("customerName"));
        summary.put(text(labels.get("customerId")), episode.get("customerId"));
        summary.put(text(labels.get("episode")), episode.get("title"));
        summary.put(text(labels.get("episodeId")), episode.get("caseId"));
        summary.put(text(labels.get("healingService")), episode.get("healingService"));
        summary.put(text(labels.get("assignedPractitioner")), episode.get("healerName"));
        summary.put(text(labels.get("episodeStatus")), episode.get("status"));
        summary.put(text(labels.get("authorizedBy")), actor + " (" + role + ")");
        summary.put(text(labels.get("generatedAt")), OffsetDateTime.now(IndiaTime.ZONE));
        return summary;
    }

    private Map<String, Object> reportRow(Map<String, Object> event, String locale) {
        Map<String, Object> details = details(event.get("details"));
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("date", event.get("eventAt"));
        row.put("event", reportEventTitle(text(event.get("eventType")), locale));
        row.put("session", event.get("sessionNumber"));
        row.put("status", reportStatus(text(event.get("status")), locale));
        row.put("healer", event.get("healerName"));
        row.put("description", event.get("description"));
        row.put("booking", event.get("bookingReference"));
        row.put("amount", details.get("amount"));
        row.put("receipt", details.get("receiptNumber"));
        return row;
    }

    private Map<String, Object> reportLabels(String locale) {
        if ("ta".equals(locale)) {
            return Map.ofEntries(
                Map.entry("title", "AuraLife அமர்வு காலவரிசை அறிக்கை"),
                Map.entry("date", "தேதி மற்றும் நேரம்"), Map.entry("event", "நிகழ்வு"),
                Map.entry("session", "அமர்வு"), Map.entry("status", "நிலை"),
                Map.entry("healer", "சிகிச்சையாளர்"), Map.entry("description", "விளக்கம்"),
                Map.entry("booking", "முன்பதிவு"), Map.entry("amount", "தொகை"),
                Map.entry("receipt", "ரசீது"), Map.entry("customer", "வாடிக்கையாளர்"),
                Map.entry("customerId", "வாடிக்கையாளர் அடையாளம்"),
                Map.entry("episode", "குணமடைதல் வழக்கு"),
                Map.entry("episodeId", "வழக்கு அடையாளம்"),
                Map.entry("healingService", "குணமடைதல் சேவை"),
                Map.entry("assignedPractitioner", "நியமிக்கப்பட்ட practitioner"),
                Map.entry("episodeStatus", "வழக்கு நிலை"),
                Map.entry("authorizedBy", "அங்கீகரிக்கப்பட்டவர்"),
                Map.entry("generatedAt", "அறிக்கை உருவாக்கம்")
            );
        }
        return Map.ofEntries(
            Map.entry("title", "AuraLife Session Timeline Report"),
            Map.entry("date", "Date & Time"), Map.entry("event", "Event"),
            Map.entry("session", "Session"), Map.entry("status", "Status"),
            Map.entry("healer", "Healer"), Map.entry("description", "Description"),
            Map.entry("booking", "Booking"), Map.entry("amount", "Amount"),
            Map.entry("receipt", "Receipt"), Map.entry("customer", "Customer"),
            Map.entry("customerId", "Customer ID"), Map.entry("episode", "Episode"),
            Map.entry("episodeId", "Episode ID"), Map.entry("healingService", "Healing Service"),
            Map.entry("assignedPractitioner", "Assigned Practitioner"),
            Map.entry("episodeStatus", "Episode Status"),
            Map.entry("authorizedBy", "Authorized by"),
            Map.entry("generatedAt", "Report generated")
        );
    }

    private String reportEventTitle(String eventType, String locale) {
        if ("ta".equals(locale)) {
            return switch (eventType) {
                case "CASE_CREATED" -> "வழக்கு உருவாக்கம்";
                case "BASELINE_ASSESSMENT" -> "தொடக்க மதிப்பீடு";
                case "BOOKING_CREATED" -> "முன்பதிவு உருவாக்கம்";
                case "BOOKING_RESCHEDULED" -> "முன்பதிவு மறுஅட்டவணை";
                case "SESSION_ACTIVITY" -> "அமர்வு செயல்பாடு";
                case "SESSION_COMPLETION_CONFIRMED" -> "அமர்வு முடிவு உறுதி";
                case "PROGRESS_ASSESSMENT" -> "முன்னேற்ற மதிப்பீடு";
                case "PAYMENT_CONFIRMED" -> "கட்டணம் உறுதி";
                case "FOLLOW_UP" -> "தொடர்பைத் தொடர்";
                case "FINAL_ASSESSMENT" -> "இறுதி மதிப்பீடு";
                default -> eventType.replace("_", " ").toLowerCase(Locale.ROOT);
            };
        }
        return eventType.replace("_", " ").toLowerCase(Locale.ROOT);
    }

    private String reportStatus(String status, String locale) {
        if (!"ta".equals(locale)) return status;
        return switch (status) {
            case "SCHEDULED" -> "அட்டவணையில்";
            case "CONFIRMED" -> "உறுதிப்படுத்தப்பட்டது";
            case "PENDING" -> "நிலுவையில்";
            case "IN_PROGRESS" -> "நடைபெறுகிறது";
            case "COMPLETED" -> "நிறைவு";
            case "CANCELLED" -> "ரத்து";
            case "RESCHEDULED" -> "மறுஅட்டவணை";
            case "NO_SHOW" -> "வரவில்லை";
            case "AWAITING_PROGRESS_ENTRY" -> "முன்னேற்ற பதிவு நிலுவையில்";
            default -> status;
        };
    }

    private Map<String, Object> event(
        Object id,
        String eventReference,
        String category,
        String eventType,
        String title,
        String description,
        OffsetDateTime eventAt,
        String status,
        Integer sessionNumber,
        Object healerId,
        Object healerName,
        Object bookingReference,
        Object bookingId,
        Map<String, Object> details,
        boolean importantMilestone
    ) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", text(id));
        item.put("eventReference", eventReference);
        item.put("category", category);
        item.put("eventType", eventType);
        item.put("title", title);
        item.put("description", description);
        item.put("eventAt", eventAt);
        item.put("status", status);
        item.put("sessionNumber", sessionNumber);
        item.put("healerId", healerId);
        item.put("healerName", healerName);
        item.put("bookingReference", bookingReference);
        item.put("bookingId", bookingId);
        item.put("importantMilestone", importantMilestone);
        item.put("details", details);
        return item;
    }

    private Map<String, Object> bookingDetails(Map<String, Object> row) {
        return details(
            "bookingId", row.get("id"), "bookingReference", row.get("booking_reference"),
            "requestedStartAt", row.get("requested_start_at"),
            "scheduledStartAt", row.get("scheduled_start_at"),
            "scheduledEndAt", row.get("scheduled_end_at"),
            "sessionType", row.get("session_type"), "bookingStatus", row.get("status"),
            "healerId", row.get("healer_id"), "healerName", row.get("healer_name")
        );
    }

    private Map<String, Object> details(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put(text(values[i]), values[i + 1]);
        }
        return result;
    }

    private Map<String, Object> details(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((key, item) -> result.put(text(key), item));
            return result;
        }
        return Map.of();
    }

    private boolean isUpcoming(Map<String, Object> event, OffsetDateTime now) {
        String status = text(event.get("status"));
        if (!List.of("SCHEDULED", "CONFIRMED", "RESCHEDULED", "PENDING").contains(status)) return false;
        OffsetDateTime eventAt = eventAt(event);
        return eventAt != null && eventAt.isAfter(now);
    }

    private static OffsetDateTime eventAt(Map<String, Object> event) {
        Object value = event.get("eventAt");
        if (value instanceof OffsetDateTime date) return date;
        if (value instanceof Instant instant) return instant.atOffset(ZoneOffset.UTC);
        return null;
    }

    private OffsetDateTime offset(Object value) {
        if (value instanceof OffsetDateTime date) return date;
        if (value instanceof Instant instant) return instant.atOffset(ZoneOffset.UTC);
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toInstant().atOffset(ZoneOffset.UTC);
        }
        if (value instanceof LocalDate date) {
            return date.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        }
        return null;
    }

    private String referenceTime(OffsetDateTime value) {
        return value == null ? "unknown" : value.toInstant().truncatedTo(ChronoUnit.SECONDS).toString();
    }

    private String bookingEventType(String status) {
        return switch (status) {
            case "CONFIRMED" -> "BOOKING_CONFIRMED";
            case "CANCELLED" -> "BOOKING_CANCELLED";
            case "NO_SHOW" -> "BOOKING_NO_SHOW";
            case "COMPLETED" -> "BOOKING_COMPLETED";
            default -> "BOOKING_STATUS_CHANGED";
        };
    }

    private String bookingTitle(String status) {
        return switch (status) {
            case "CONFIRMED" -> "Booking confirmed";
            case "CANCELLED" -> "Booking cancelled";
            case "NO_SHOW" -> "Booking no show";
            case "COMPLETED" -> "Booking completed";
            default -> "Booking status changed";
        };
    }

    private String manualCategory(String eventType) {
        if (eventType.contains("SESSION")) return "SESSIONS";
        if (eventType.contains("PROGRESS")) return "PROGRESS";
        if (eventType.contains("HEALER")) return "HEALER";
        return "CASE";
    }

    private Map<String, Object> parsePayload(String value) {
        if (!StringUtils.hasText(value)) return Map.of();
        try {
            return mapper.readValue(value, new TypeReference<Map<String, Object>>() {});
        } catch (JacksonException ex) {
            throw new IllegalStateException("Stored timeline payload is invalid.", ex);
        }
    }

    private List<String> stringList(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        return list.stream()
            .filter(item -> item != null)
            .map(item -> item.toString())
            .toList();
    }

    private Integer number(Object value) {
        if (value instanceof Number number) return number.intValue();
        return null;
    }

    private Object first(Object first, Object second) {
        return first == null || !StringUtils.hasText(text(first)) ? second : first;
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
