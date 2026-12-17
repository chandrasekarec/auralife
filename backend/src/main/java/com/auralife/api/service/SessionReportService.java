package com.auralife.api.service;

import com.auralife.api.exception.ApiException;
import com.auralife.api.dto.ApprovalSubmitRequest;
import com.auralife.api.time.IndiaTime;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class SessionReportService {
    private final JdbcTemplate jdbc;
    private final ApprovalWorkflowService approvals;
    private final RecordLifecycleService lifecycle;
    private final ReportExportService exports;

    public SessionReportService(JdbcTemplate jdbc, ApprovalWorkflowService approvals,
        RecordLifecycleService lifecycle, ReportExportService exports) {
        this.jdbc = jdbc;
        this.approvals = approvals;
        this.lifecycle = lifecycle;
        this.exports = exports;
    }

    public List<Map<String, Object>> list(String search, String status, String format,
            LocalDate from, LocalDate to, UUID customerId, UUID healerId, Integer sessionNumber) {
        return listForRole(search, status, format, from, to, customerId, null, healerId,
            sessionNumber, "ADMIN", null);
    }

    public List<Map<String, Object>> listForRole(String search, String status, String format,
            LocalDate from, LocalDate to, UUID customerId, UUID episodeId, UUID healerId,
            Integer sessionNumber, String role, UUID actorId) {
        String normalizedRole = requireRole(role);
        OffsetDateTime fromStart = from == null ? null : from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime toEnd = to == null ? null : to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        return jdbc.queryForList("""
            SELECT ts.id AS session_id, a.id AS appointment_id, a.booking_reference,
                   a.case_episode_id, ce.case_ref, ce.title AS case_title,
                   a.customer_id, c.full_name AS customer_name, h.id AS healer_id,
                   h.display_name AS healer_name, a.session_type AS session_format,
                   CASE WHEN ts.status='SCHEDULED' AND a.status='CANCELLED' THEN 'CANCELLED'
                        WHEN ts.status='SCHEDULED' AND a.status='RESCHEDULED' THEN 'RESCHEDULED'
                        ELSE ts.status::text END AS session_status,
                   ts.actual_start_at, ts.actual_end_at, ts.actual_end_at AS completion_date,
                   a.scheduled_start_at, sr.submitted_at,sr.approval_status,
                   rl.status AS lifecycle_status,
                   sr.approval_submission_id,sr.approval_version,
                   (SELECT count(*) FROM auralife.therapy_sessions ts2
                    JOIN auralife.appointments a2 ON a2.id=ts2.appointment_id
                    WHERE ((a.case_episode_id IS NULL AND a2.id=a.id)
                           OR a2.case_episode_id=a.case_episode_id)
                      AND (coalesce(a2.scheduled_start_at,a2.requested_start_at), ts2.id) <=
                          (coalesce(a.scheduled_start_at,a.requested_start_at), ts.id)) AS session_number,
                   (SELECT count(*) FROM auralife.therapy_sessions tx
                    JOIN auralife.appointments ax ON ax.id=tx.appointment_id
                    WHERE ((a.case_episode_id IS NULL AND ax.id=a.id)
                           OR ax.case_episode_id=a.case_episode_id)) AS case_session_count
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            JOIN auralife.customers c ON c.id=a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id=a.case_episode_id
            LEFT JOIN auralife.healers h ON h.id=a.healer_id
            LEFT JOIN auralife.session_reports sr ON sr.therapy_session_id=ts.id
            LEFT JOIN auralife.record_lifecycles rl
              ON rl.record_type='SESSION_REPORT' AND rl.record_id=ts.id
            WHERE (?::text IS NULL OR lower(c.full_name) LIKE '%' || lower(?) || '%' OR
                   lower(c.id::text) LIKE '%' || lower(?) || '%' OR
                   lower(coalesce(ce.case_ref,'')) LIKE '%' || lower(?) || '%' OR
                   lower(coalesce(ce.id::text,'')) LIKE '%' || lower(?) || '%')
              AND (?::text IS NULL OR
                   (CASE WHEN ts.status='SCHEDULED' AND a.status='CANCELLED' THEN 'CANCELLED'
                         WHEN ts.status='SCHEDULED' AND a.status='RESCHEDULED' THEN 'RESCHEDULED'
                         ELSE ts.status::text END) = ?)
              AND (?::text IS NULL OR a.session_type::text = ?)
              AND (?::timestamptz IS NULL OR a.scheduled_start_at >= ?::timestamptz)
              AND (?::timestamptz IS NULL OR a.scheduled_start_at < ?::timestamptz)
              AND (?::uuid IS NULL OR c.id = ?)
              AND (?::uuid IS NULL OR a.case_episode_id = ?)
              AND (?::uuid IS NULL OR h.id = ?)
              AND (?::integer IS NULL OR (SELECT count(*) FROM auralife.therapy_sessions ts3
                    JOIN auralife.appointments a3 ON a3.id=ts3.appointment_id
                    WHERE ((a.case_episode_id IS NULL AND a3.id=a.id)
                           OR a3.case_episode_id=a.case_episode_id)
                      AND (coalesce(a3.scheduled_start_at,a3.requested_start_at), ts3.id) <=
                          (coalesce(a.scheduled_start_at,a.requested_start_at), ts.id)) = ?)
              AND (?::text='ADMIN'
                   OR (?::text='HEALER' AND h.user_id=?)
                   OR (?::text='LEAD_PRACTITIONER' AND EXISTS (
                       SELECT 1 FROM auralife.case_assignment_history cah
                       JOIN auralife.healers team_healer ON team_healer.id=cah.healer_id AND team_healer.active=true
                       WHERE cah.case_episode_id=a.case_episode_id AND cah.healer_id=a.healer_id
                         AND cah.unassigned_at IS NULL
                         AND cah.status IN ('ACTIVE','ON_HOLD','REASSIGNMENT_REQUESTED')))
            ORDER BY a.scheduled_start_at DESC NULLS LAST, ts.created_at DESC
            """, search, search, search, search, search, status, status, format, format,
                fromStart, fromStart, toEnd, toEnd, customerId, customerId, episodeId, episodeId,
                healerId, healerId, sessionNumber, sessionNumber, normalizedRole,
                normalizedRole, actorId, normalizedRole, actorId);
    }

    public Map<String, Object> detail(UUID sessionId) {
        return detailForRole(sessionId, "ADMIN", null);
    }

    public Map<String, Object> detailForRole(UUID sessionId, String role, UUID actorId) {
        String normalizedRole = requireRole(role);
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT ts.id AS session_id, a.id AS appointment_id, a.booking_reference,
                   a.case_episode_id, ce.case_ref, ce.title AS case_title,
                   a.customer_id, c.full_name AS customer_name, c.phone_e164, c.guest_email,
                   h.id AS healer_id, h.display_name AS healer_name, a.session_type AS session_format,
                   CASE WHEN ts.status='SCHEDULED' AND a.status='CANCELLED' THEN 'CANCELLED'
                        WHEN ts.status='SCHEDULED' AND a.status='RESCHEDULED' THEN 'RESCHEDULED'
                        ELSE ts.status::text END AS session_status,
                   ts.actual_start_at, ts.actual_end_at, ts.actual_end_at AS completion_date,
                   a.scheduled_start_at,
                   sr.id AS report_id, sr.objectives, sr.healer_observations, sr.activities_performed,
                   sr.customer_feedback, sr.outcome, sr.follow_up_recommendations, sr.next_session_at,
                   sr.submitted_at, sr.submitted_by,sr.approval_status,
                   sr.approval_submission_id,sr.approval_version,sr.approved_by,sr.approved_at,
                   rl.status AS lifecycle_status,
                   (SELECT count(*) FROM auralife.therapy_sessions ts2
                    JOIN auralife.appointments a2 ON a2.id=ts2.appointment_id
                    WHERE ((a.case_episode_id IS NULL AND a2.id=a.id)
                           OR a2.case_episode_id=a.case_episode_id)
                      AND (coalesce(a2.scheduled_start_at,a2.requested_start_at), ts2.id) <=
                          (coalesce(a.scheduled_start_at,a.requested_start_at), ts.id)) AS session_number,
                   (SELECT count(*) FROM auralife.therapy_sessions tx
                    JOIN auralife.appointments ax ON ax.id=tx.appointment_id
                    WHERE ((a.case_episode_id IS NULL AND ax.id=a.id)
                           OR ax.case_episode_id=a.case_episode_id)) AS case_session_count
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            JOIN auralife.customers c ON c.id=a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id=a.case_episode_id
            LEFT JOIN auralife.healers h ON h.id=a.healer_id
            LEFT JOIN auralife.session_reports sr ON sr.therapy_session_id=ts.id
            LEFT JOIN auralife.record_lifecycles rl
              ON rl.record_type='SESSION_REPORT' AND rl.record_id=ts.id
            WHERE ts.id=?
              AND (?::text='ADMIN'
                   OR (?::text='HEALER' AND h.user_id=?)
                   OR (?::text='LEAD_PRACTITIONER' AND EXISTS (
                       SELECT 1 FROM auralife.case_assignment_history cah
                       JOIN auralife.healers team_healer ON team_healer.id=cah.healer_id AND team_healer.active=true
                       WHERE cah.case_episode_id=a.case_episode_id AND cah.healer_id=a.healer_id
                         AND cah.unassigned_at IS NULL
                         AND cah.status IN ('ACTIVE','ON_HOLD','REASSIGNMENT_REQUESTED')))
            """, sessionId, normalizedRole, normalizedRole, actorId, normalizedRole, actorId);
        if (rows.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "The session was not found.");
        Map<String, Object> result = rows.get(0);
        Map<String, Object> lifecycleDetail = lifecycle.detailIfExists("SESSION_REPORT", sessionId);
        if (lifecycleDetail != null) result.put("lifecycle", lifecycleDetail);
        return result;
    }

    public ReportExportService.ReportFile export(String reportType, String format, UUID sessionId,
            String search, LocalDate from, LocalDate to, UUID customerId, UUID episodeId,
            UUID healerId, Integer sessionNumber, String role, UUID actorId) {
        String type = reportType == null ? "SESSION_HISTORY" : reportType.trim().toUpperCase(Locale.ROOT);
        List<ReportExportService.ReportColumn> columns;
        List<Map<String, Object>> rows;
        String title;
        if (sessionId != null) {
            Map<String, Object> report = detailForRole(sessionId, role, actorId);
            title = "Individual Session Report";
            columns = List.of(
                new ReportExportService.ReportColumn("section", "Section", false, false),
                new ReportExportService.ReportColumn("details", "Details", false, false));
            rows = individualReportRows(report);
        } else {
            List<Map<String, Object>> sessions = listForRole(search, null, null, from, to,
                customerId, episodeId, healerId, sessionNumber, role, actorId);
            if ("CUSTOMER_HISTORY".equals(type) && customerId == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "CUSTOMER_REQUIRED",
                    "Select a customer before generating customer session history.");
            }
            if ("HEALER_SESSIONS".equals(type) && healerId == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "HEALER_REQUIRED",
                    "Select a healer before generating healer session reports.");
            }
            switch (type) {
                case "CUSTOMER_HISTORY" -> title = "Customer Session History";
                case "HEALER_SESSIONS" -> title = "Healer Session Reports";
                case "DATE_SUMMARY" -> title = "Date-wise Session Summary";
                case "SESSION_HISTORY" -> title = "Session History";
                default -> throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REPORT_TYPE",
                    "Choose a supported session report type.");
            }
            if ("DATE_SUMMARY".equals(type)) {
                columns = List.of(
                    new ReportExportService.ReportColumn("session_date", "Session date", true, false),
                    new ReportExportService.ReportColumn("total", "Total sessions", false, false),
                    new ReportExportService.ReportColumn("completed", "Completed", false, false),
                    new ReportExportService.ReportColumn("pending", "Pending", false, false),
                    new ReportExportService.ReportColumn("cancelled", "Cancelled", false, false),
                    new ReportExportService.ReportColumn("missed", "Missed", false, false),
                    new ReportExportService.ReportColumn("rescheduled", "Rescheduled", false, false));
                rows = summarizeByDate(sessions);
            } else {
                columns = sessionColumns();
                rows = sessions;
            }
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalSessions", rows.size());
        summary.put("completedSessions", rows.stream()
            .filter(row -> "COMPLETED".equals(row.get("session_status"))).count());
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("from", from);
        filters.put("to", to);
        filters.put("customerId", customerId);
        filters.put("episodeId", episodeId);
        filters.put("healerId", healerId);
        filters.put("reportType", type);
        return exports.export(new ReportExportService.ReportDocument(title, columns, rows, filters,
            summary, OffsetDateTime.now(IndiaTime.ZONE)), format);
    }

    private List<ReportExportService.ReportColumn> sessionColumns() {
        return List.of(
            new ReportExportService.ReportColumn("session_id", "Session ID", false, false),
            new ReportExportService.ReportColumn("customer_name", "Customer", false, false),
            new ReportExportService.ReportColumn("customer_id", "Customer ID", false, false),
            new ReportExportService.ReportColumn("case_ref", "Case / Episode", false, false),
            new ReportExportService.ReportColumn("healer_name", "Healer", false, false),
            new ReportExportService.ReportColumn("session_number", "Session number", false, false),
            new ReportExportService.ReportColumn("scheduled_start_at", "Session date & time", true, false),
            new ReportExportService.ReportColumn("session_format", "Format", false, false),
            new ReportExportService.ReportColumn("session_status", "Status", false, false),
            new ReportExportService.ReportColumn("completion_date", "Completion date", true, false),
            new ReportExportService.ReportColumn("submitted_at", "Report submitted", true, false));
    }

    private List<Map<String, Object>> individualReportRows(Map<String, Object> report) {
        List<Map<String, Object>> rows = new ArrayList<>();
        addReportRow(rows, "Customer", report.get("customer_name") + " · " + report.get("customer_id"));
        addReportRow(rows, "Case / Episode", value(report.get("case_title")) + " · "
            + value(report.get("case_ref")) + " · " + value(report.get("case_episode_id")));
        addReportRow(rows, "Session", report.get("session_id") + " · "
            + report.get("session_number") + " of " + report.get("case_session_count"));
        addReportRow(rows, "Healer", value(report.get("healer_name")));
        addReportRow(rows, "Date / Format / Status", value(report.get("scheduled_start_at")) + " · "
            + value(report.get("session_format")) + " · " + value(report.get("session_status")));
        addReportRow(rows, "Objectives", value(report.get("objectives")));
        addReportRow(rows, "Healer observations", value(report.get("healer_observations")));
        addReportRow(rows, "Activities performed", value(report.get("activities_performed")));
        addReportRow(rows, "Customer feedback", value(report.get("customer_feedback")));
        addReportRow(rows, "Outcome", value(report.get("outcome")));
        addReportRow(rows, "Follow-up recommendations", value(report.get("follow_up_recommendations")));
        addReportRow(rows, "Next session", value(report.get("next_session_at")));
        addReportRow(rows, "Report submitted", value(report.get("submitted_at")));
        return rows;
    }

    private void addReportRow(List<Map<String, Object>> rows, String section, Object details) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("section", section);
        row.put("details", details);
        rows.add(row);
    }

    private List<Map<String, Object>> summarizeByDate(List<Map<String, Object>> sessions) {
        Map<LocalDate, long[]> totals = new TreeMap<>();
        for (Map<String, Object> session : sessions) {
            LocalDate date = localDate(session.get("scheduled_start_at"));
            if (date == null) continue;
            long[] counts = totals.computeIfAbsent(date, ignored -> new long[6]);
            counts[0]++;
            switch (String.valueOf(session.get("session_status"))) {
                case "COMPLETED" -> counts[1]++;
                case "SCHEDULED", "IN_PROGRESS" -> counts[2]++;
                case "CANCELLED" -> counts[3]++;
                case "MISSED" -> counts[4]++;
                case "RESCHEDULED" -> counts[5]++;
                default -> { }
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        totals.forEach((date, counts) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("session_date", date);
            row.put("total", counts[0]);
            row.put("completed", counts[1]);
            row.put("pending", counts[2]);
            row.put("cancelled", counts[3]);
            row.put("missed", counts[4]);
            row.put("rescheduled", counts[5]);
            rows.add(row);
        });
        return rows;
    }

    private LocalDate localDate(Object value) {
        if (value instanceof OffsetDateTime dateTime) return dateTime.atZoneSameInstant(IndiaTime.ZONE).toLocalDate();
        if (value instanceof Timestamp timestamp) return timestamp.toInstant().atZone(IndiaTime.ZONE).toLocalDate();
        if (value instanceof LocalDateTime dateTime) return dateTime.atZone(ZoneId.systemDefault())
            .withZoneSameInstant(IndiaTime.ZONE).toLocalDate();
        if (value instanceof LocalDate date) return date;
        return null;
    }

    private String requireRole(String role) {
        String normalized = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
        if (!List.of("ADMIN", "LEAD_PRACTITIONER", "HEALER").contains(normalized)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SESSION_REPORT_ROLE_REQUIRED",
                "You are not authorized to view internal session reports.");
        }
        return normalized;
    }

    private String value(Object value) {
        return value == null ? "Not recorded" : value.toString();
    }

    @Transactional
    public Map<String, Object> save(UUID sessionId, UUID actorId, Map<String, Object> body) {
        if (jdbc.queryForObject("SELECT count(*) FROM auralife.therapy_sessions WHERE id=?", Integer.class, sessionId) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "The session was not found.");
        }
        if (body == null) throw new ApiException(HttpStatus.BAD_REQUEST, "REPORT_REQUIRED", "Enter the session report.");
        List<String> statuses = jdbc.query("""
            SELECT approval_status FROM auralife.session_reports
            WHERE therapy_session_id=? FOR UPDATE
            """, (rs, row) -> rs.getString("approval_status"), sessionId);
        if (!statuses.isEmpty() && List.of("PENDING_REVIEW", "UNDER_REVIEW", "APPROVED")
            .contains(statuses.get(0))) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_REPORT_NOT_EDITABLE",
                "A submitted or finalized session report cannot be edited.");
        }
        Map<String, Object> original = jdbc.query("""
            SELECT objectives,healer_observations,activities_performed,customer_feedback,
                   outcome,follow_up_recommendations,next_session_at
            FROM auralife.session_reports WHERE therapy_session_id=?
            """, (rs, row) -> {
                Map<String, Object> item = new java.util.LinkedHashMap<>();
                item.put("objectives", rs.getString("objectives"));
                item.put("healerObservations", rs.getString("healer_observations"));
                item.put("activitiesPerformed", rs.getString("activities_performed"));
                item.put("customerFeedback", rs.getString("customer_feedback"));
                item.put("outcome", rs.getString("outcome"));
                item.put("followUpRecommendations", rs.getString("follow_up_recommendations"));
                item.put("nextSessionAt", rs.getObject("next_session_at"));
                return item;
            }, sessionId).stream().findFirst().orElse(Map.of());
        jdbc.update("""
            INSERT INTO auralife.session_reports(therapy_session_id, objectives, healer_observations,
                activities_performed, customer_feedback, outcome, follow_up_recommendations,
                next_session_at, submitted_by, submitted_at,approval_status)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?::timestamptz, NULL, NULL,'DRAFT')
            ON CONFLICT (therapy_session_id) DO UPDATE SET
                objectives=excluded.objectives, healer_observations=excluded.healer_observations,
                activities_performed=excluded.activities_performed, customer_feedback=excluded.customer_feedback,
                outcome=excluded.outcome, follow_up_recommendations=excluded.follow_up_recommendations,
                next_session_at=excluded.next_session_at, submitted_by=NULL,
                submitted_at=NULL,approval_status='DRAFT',updated_at=now()
            """, sessionId, text(body, "objectives"), text(body, "healerObservations"),
            text(body, "activitiesPerformed"), text(body, "customerFeedback"), text(body, "outcome"),
            text(body, "followUpRecommendations"), text(body, "nextSessionAt"));
        Map<String, Object> context = jdbc.queryForMap("""
            SELECT a.customer_id,a.case_episode_id,ts.id AS therapy_session_id
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            WHERE ts.id=?
            """, sessionId);
        approvals.saveDraft(new ApprovalSubmitRequest(
            "SESSION_REPORT", "SUBMIT_FOR_REVIEW", sessionId,
            (UUID) context.get("customer_id"), (UUID) context.get("case_episode_id"),
            (UUID) context.get("therapy_session_id"), "NORMAL", body, original), actorId);
        return detail(sessionId);
    }

    @Transactional
    public Map<String, Object> submit(UUID sessionId, UUID actorId) {
        List<UUID> submissionIds = jdbc.query("""
            SELECT approval_submission_id FROM auralife.session_reports
            WHERE therapy_session_id=? FOR UPDATE
            """, (rs, row) -> rs.getObject("approval_submission_id", UUID.class), sessionId)
            ;
        if (submissionIds.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SESSION_REPORT_DRAFT_NOT_FOUND",
                "Save the session report as a draft before submitting it.");
        }
        UUID submissionId = submissionIds.get(0);
        if (submissionId == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SESSION_REPORT_DRAFT_NOT_FOUND",
                "Save the session report as a draft before submitting it.");
        }
        approvals.submitDraft(submissionId, actorId);
        return detail(sessionId);
    }

    @Transactional
    public Map<String, Object> submitForHealer(UUID actorId, UUID appointmentId,
        Map<String, Object> body) {
        UUID sessionId = assignedSession(actorId, appointmentId);
        save(sessionId, actorId, body);
        return submit(sessionId, actorId);
    }

    @Transactional
    public Map<String, Object> saveDraftForHealer(UUID actorId, UUID appointmentId,
        Map<String, Object> body) {
        UUID sessionId = assignedSession(actorId, appointmentId);
        return save(sessionId, actorId, body);
    }

    private UUID assignedSession(UUID actorId, UUID appointmentId) {
        return jdbc.query("""
            SELECT ts.id FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            JOIN auralife.healers h ON h.id=a.healer_id
            WHERE a.id=? AND h.user_id=?
            """, (rs, row) -> rs.getObject("id", UUID.class), appointmentId, actorId)
            .stream().findFirst().orElseThrow(() ->
                new ApiException(HttpStatus.FORBIDDEN, "SESSION_NOT_ASSIGNED",
                    "This session is not assigned to this healer."));
    }

    private String text(Map<String, Object> body, String key) {
        Object value = body.get(key);
        return value == null || !StringUtils.hasText(value.toString()) ? null : value.toString().trim();
    }
}
