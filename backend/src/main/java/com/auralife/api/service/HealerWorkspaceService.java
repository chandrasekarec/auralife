package com.auralife.api.service;

import com.auralife.api.dto.HealerDailyScheduleResponse;
import com.auralife.api.dto.CaseProgressNoteRequest;
import com.auralife.api.dto.HealerSessionEntryRequest;
import com.auralife.api.dto.HealerFollowUpRequest;
import com.auralife.api.dto.CaseReassignmentRequest;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.HealerRepository;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HealerWorkspaceService {
    private final HealerRepository healerRepository;
    private final JdbcTemplate jdbcTemplate;
    private final EncryptedHealerNoteService encryptedNotes;

    public HealerWorkspaceService(
        HealerRepository healerRepository,
        JdbcTemplate jdbcTemplate,
        EncryptedHealerNoteService encryptedNotes
    ) {
        this.healerRepository = healerRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.encryptedNotes = encryptedNotes;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> schedule(UUID userId, LocalDate date) {
        UUID healerId = healerRepository.findByUserId(userId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND",
                "No active healer profile is linked to this login."
            ))
            .getId();
        OffsetDateTime from = date.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime to = date.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();

        List<HealerDailyScheduleResponse> appointments = jdbcTemplate.query("""
            SELECT a.id, a.booking_reference,a.customer_id,c.full_name,a.case_episode_id,ce.title AS case_name,
                   ce.case_ref,
                   '••••' || right(c.phone_e164,4) AS customer_phone,
                   a.session_type, a.booking_type, a.duration_minutes, a.special_instructions,
                   ts.duration_minutes AS actual_duration_minutes,
                   a.preferred_time_slot, a.healing_purpose,
                   a.client_photo_url, a.scheduled_start_at, a.scheduled_end_at, a.status,
                   CASE WHEN a.status='NO_SHOW' THEN COALESCE(ts.status,'MISSED')
                        WHEN COALESCE(ts.status,'SCHEDULED')='SCHEDULED' AND a.status='RESCHEDULED' THEN 'RESCHEDULED'
                        ELSE COALESCE(ts.status,'SCHEDULED') END AS session_status
            FROM auralife.appointments a
            JOIN auralife.customers c ON c.id = a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id=a.case_episode_id AND ce.customer_id=a.customer_id
            LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
            WHERE a.healer_id = ?
              AND a.scheduled_start_at >= ? AND a.scheduled_start_at < ?
              AND a.status IN ('CONFIRMED', 'RESCHEDULED', 'COMPLETED', 'NO_SHOW')
              AND EXISTS (
                SELECT 1 FROM auralife.case_assignment_history cah
                WHERE cah.case_episode_id=a.case_episode_id AND cah.healer_id=?
                  AND cah.unassigned_at IS NULL
              )
            ORDER BY a.scheduled_start_at
            """, (rs, row) -> new HealerDailyScheduleResponse(
                rs.getObject("id", UUID.class),
                rs.getString("booking_reference"),
                rs.getObject("customer_id",UUID.class),
                rs.getString("full_name"),
                rs.getString("customer_phone"),
                rs.getString("session_type"),
                rs.getString("preferred_time_slot"),
                rs.getString("healing_purpose"),
                rs.getString("client_photo_url"),
                rs.getObject("scheduled_start_at", OffsetDateTime.class),
                rs.getObject("scheduled_end_at", OffsetDateTime.class),
                rs.getString("status"), rs.getString("session_status"),
                rs.getObject("case_episode_id",UUID.class),rs.getString("case_name"),
                rs.getString("case_ref"),rs.getString("booking_type"),
                rs.getObject("duration_minutes",Integer.class),
                rs.getObject("actual_duration_minutes",Integer.class),
                rs.getString("special_instructions")
            ), healerId, from, to, healerId);

        Long dailyCompleted = jdbcTemplate.queryForObject("""
            SELECT count(*)
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id = ts.appointment_id
            WHERE a.healer_id = ?
              AND ts.status = 'COMPLETED'
              AND ts.actual_end_at >= ? AND ts.actual_end_at < ?
            """, Long.class, healerId, from, to);
        Long lifetimeCompleted = jdbcTemplate.queryForObject("""
            SELECT count(*)
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id = ts.appointment_id
            WHERE a.healer_id = ? AND ts.status = 'COMPLETED'
            """, Long.class, healerId);

        return Map.of(
            "date", date,
            "dailyCompleted", dailyCompleted == null ? 0L : dailyCompleted,
            "lifetimeCompleted", lifetimeCompleted == null ? 0L : lifetimeCompleted,
            "appointments", appointments
        );
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> scheduleRange(UUID userId,LocalDate from,LocalDate to) {
        if(to.isBefore(from)||java.time.temporal.ChronoUnit.DAYS.between(from,to)>62)
            throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_SCHEDULE_RANGE","Choose a schedule range of up to 63 days.");
        UUID healerId=healerId(userId);
        OffsetDateTime start=from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime end=to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        return jdbcTemplate.query("""
            SELECT a.id,a.booking_reference,a.customer_id,c.full_name AS customer_name,
                a.case_episode_id,ce.case_ref,ce.title AS case_name,a.session_type,a.booking_type,a.status,
                a.duration_minutes,ts.duration_minutes AS actual_duration_minutes,
                a.special_instructions,a.scheduled_start_at,a.scheduled_end_at,a.healing_purpose,
                ts.id AS therapy_session_id,
                CASE WHEN a.status='NO_SHOW' THEN COALESCE(ts.status,'MISSED')
                     WHEN COALESCE(ts.status,'SCHEDULED')='SCHEDULED' AND a.status='RESCHEDULED' THEN 'RESCHEDULED'
                     ELSE COALESCE(ts.status,'SCHEDULED') END AS session_status
            FROM auralife.appointments a JOIN auralife.customers c ON c.id=a.customer_id
              LEFT JOIN auralife.case_episodes ce ON ce.id=a.case_episode_id AND ce.customer_id=a.customer_id
              LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
            WHERE a.healer_id=? AND a.scheduled_start_at>=? AND a.scheduled_start_at<?
              AND a.status IN ('CONFIRMED','RESCHEDULED','COMPLETED','NO_SHOW')
              AND EXISTS (
                SELECT 1 FROM auralife.case_assignment_history cah
                WHERE cah.case_episode_id=a.case_episode_id AND cah.healer_id=?
                  AND cah.unassigned_at IS NULL
              )
            ORDER BY a.scheduled_start_at
            """,(rs,row)->{Map<String,Object> m=new java.util.LinkedHashMap<>();m.put("appointmentId",rs.getObject("id",UUID.class));m.put("bookingReference",rs.getString("booking_reference"));m.put("customerId",rs.getObject("customer_id",UUID.class));m.put("customerName",rs.getString("customer_name"));m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));m.put("caseReference",rs.getString("case_ref"));m.put("caseName",rs.getString("case_name"));m.put("sessionType",rs.getString("session_type"));m.put("bookingType",rs.getString("booking_type"));m.put("bookingStatus",rs.getString("status"));m.put("durationMinutes",rs.getObject("duration_minutes",Integer.class));m.put("actualDurationMinutes",rs.getObject("actual_duration_minutes",Integer.class));m.put("specialInstructions",rs.getString("special_instructions"));m.put("scheduledStartAt",rs.getObject("scheduled_start_at",OffsetDateTime.class));m.put("scheduledEndAt",rs.getObject("scheduled_end_at",OffsetDateTime.class));m.put("healingPurpose",rs.getString("healing_purpose"));m.put("therapySessionId",rs.getObject("therapy_session_id",UUID.class));m.put("sessionStatus",rs.getString("session_status")==null?"SCHEDULED":rs.getString("session_status"));return m;},healerId,start,end,healerId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboardSummary(UUID userId) {
        UUID healerId = healerId(userId);
        OffsetDateTime todayStart = LocalDate.now(IndiaTime.ZONE)
            .atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime tomorrowStart = LocalDate.now(IndiaTime.ZONE).plusDays(1)
            .atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        Map<String, Object> metrics = jdbcTemplate.queryForMap("""
            WITH assigned_cases AS (
              SELECT DISTINCT ce.id, ce.status, ce.customer_id
              FROM auralife.case_episodes ce
              JOIN auralife.case_assignment_history cah ON cah.case_episode_id=ce.id
              WHERE cah.healer_id=? AND cah.unassigned_at IS NULL
            ),
            assigned_appointments AS (
              SELECT DISTINCT a.id, a.customer_id, a.scheduled_start_at, a.status,
                     COALESCE(ts.status,'SCHEDULED') AS session_status,
                     ts.actual_end_at, hse.status AS entry_status
              FROM auralife.appointments a
              LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
              LEFT JOIN auralife.healer_session_entries hse ON hse.therapy_session_id=ts.id
              JOIN assigned_cases ac ON ac.id=a.case_episode_id
              WHERE a.healer_id=?
            ),
            session_totals AS (
              SELECT count(*) FILTER (WHERE aa.scheduled_start_at>=? AND aa.scheduled_start_at<?
                        AND aa.status IN ('CONFIRMED','RESCHEDULED','COMPLETED','NO_SHOW')) AS today_sessions,
                     count(*) FILTER (WHERE aa.session_status='COMPLETED'
                        AND aa.actual_end_at>=? AND aa.actual_end_at<?) AS completed_sessions_today,
                     count(*) FILTER (WHERE aa.scheduled_start_at>=now()
                        AND aa.status IN ('CONFIRMED','RESCHEDULED')
                        AND aa.session_status IN ('SCHEDULED','RESCHEDULED','IN_PROGRESS')) AS upcoming_sessions,
                     count(*) FILTER (WHERE aa.session_status='COMPLETED') AS completed_sessions,
                     count(*) FILTER (WHERE aa.status IN ('CONFIRMED','RESCHEDULED')
                        AND aa.session_status IN ('SCHEDULED','RESCHEDULED')) AS pending_sessions,
                     count(*) FILTER (WHERE aa.session_status='IN_PROGRESS'
                        OR aa.entry_status='DRAFT') AS pending_session_entries,
                     count(*) FILTER (WHERE aa.status='NO_SHOW'
                        OR aa.session_status='MISSED') AS missed_sessions,
                     count(*) FILTER (WHERE aa.session_status IN ('COMPLETED','MISSED')) AS terminal_sessions
              FROM assigned_appointments aa
            ),
            attendance_totals AS (
              SELECT count(*) FILTER (WHERE latest.attendance_status='CUSTOMER_NO_SHOW') AS no_show_count
              FROM (
                SELECT DISTINCT ON (ar.appointment_id)
                       ar.appointment_id,ar.attendance_status
                FROM auralife.appointment_attendance_records ar
                JOIN assigned_appointments aa ON aa.id=ar.appointment_id
                WHERE ar.healer_id=?
                ORDER BY ar.appointment_id,ar.recorded_at DESC,ar.id DESC
              ) latest
            )
            SELECT st.today_sessions, st.completed_sessions_today, st.upcoming_sessions,
                   st.completed_sessions, st.pending_sessions, st.pending_session_entries,
                   st.missed_sessions,
                   (SELECT count(*) FROM assigned_cases
                    WHERE status IN ('ACTIVE','REOPENED','MAINTENANCE')) AS active_assigned_cases,
                   (SELECT count(DISTINCT customer_id) FROM assigned_cases) AS total_assigned_customers,
                   (SELECT count(*) FROM auralife.case_assignment_history cah
                    WHERE cah.healer_id=? AND cah.unassigned_at IS NULL
                      AND cah.assigned_at>=now()-interval '7 days') AS new_case_assignments,
                   (SELECT count(*) FROM auralife.appointment_reschedule_requests rr
                    JOIN assigned_appointments aa ON aa.id=rr.appointment_id
                    WHERE rr.status='PENDING') AS pending_reschedule_requests,
                   (SELECT count(*) FROM auralife.case_notes cn
                    JOIN assigned_cases ac ON ac.id=cn.case_episode_id
                    WHERE cn.is_current=true
                      AND cn.approval_status IN ('PENDING_REVIEW','UNDER_REVIEW')) AS pending_case_updates,
                   CASE WHEN st.terminal_sessions=0 THEN 0
                        ELSE round(100.0*st.completed_sessions/st.terminal_sessions,1) END AS completion_rate,
                   (SELECT count(*) FROM (
                      SELECT aa.id FROM assigned_appointments aa WHERE aa.status='RESCHEDULED'
                      UNION
                      SELECT ash.appointment_id
                      FROM auralife.appointment_schedule_change_history ash
                      JOIN assigned_appointments aa ON aa.id=ash.appointment_id
                   ) rescheduled) AS rescheduled_sessions,
                   at.no_show_count
            FROM session_totals st CROSS JOIN attendance_totals at
            """, healerId, healerId, todayStart, tomorrowStart, todayStart,
            tomorrowStart, healerId, healerId);
        metrics.put("totalAssignedCases", jdbcTemplate.queryForObject("""
            SELECT count(DISTINCT ce.id)
            FROM auralife.case_episodes ce
            JOIN auralife.case_assignment_history cah ON cah.case_episode_id=ce.id
            WHERE cah.healer_id=? AND cah.unassigned_at IS NULL
            """, Long.class, healerId));
        metrics.put("pending_follow_ups", jdbcTemplate.queryForObject("""
            SELECT count(*)
            FROM auralife.healer_follow_ups f
            WHERE f.healer_user_id=? AND f.status='PENDING'
              AND EXISTS (
                SELECT 1 FROM auralife.case_assignment_history cah
                JOIN auralife.healers h ON h.id=cah.healer_id
                WHERE cah.case_episode_id=f.case_episode_id
                  AND h.user_id=? AND cah.unassigned_at IS NULL
              )
            """, Long.class, userId, userId));
        metrics.put("displayName", jdbcTemplate.queryForObject(
            "SELECT display_name FROM auralife.healers WHERE id=?",
            String.class, healerId));
        LocalDate today = LocalDate.now(IndiaTime.ZONE);
        metrics.put("todayActivity", caseActivity(healerId, today, today));
        metrics.put("recentCustomerActivities", caseActivity(healerId, today.minusDays(30), null));
        return metrics;
    }

    private List<Map<String,Object>> caseActivity(UUID healerId, LocalDate from, LocalDate to) {
        OffsetDateTime start = from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime end = to == null ? null
            : to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        return jdbcTemplate.query("""
            SELECT ct.id,ct.event_type,ct.title,ct.description,ct.event_at,
                   ce.case_ref,c.full_name AS customer_name
            FROM auralife.case_timeline ct
            JOIN auralife.case_episodes ce ON ce.id=ct.case_episode_id
            JOIN auralife.customers c ON c.id=ce.customer_id
            WHERE ct.event_at>=? AND (?::timestamptz IS NULL OR ct.event_at<?)
              AND EXISTS (
                SELECT 1 FROM auralife.case_assignment_history cah
                WHERE cah.case_episode_id=ce.id AND cah.healer_id=?
                  AND cah.unassigned_at IS NULL
              )
            ORDER BY ct.event_at DESC
            LIMIT 12
            """, (rs, row) -> {
                Map<String,Object> item = new java.util.LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("eventType", rs.getString("event_type"));
                item.put("title", rs.getString("title"));
                item.put("description", rs.getString("description"));
                item.put("eventAt", rs.getObject("event_at", OffsetDateTime.class));
                item.put("caseReference", rs.getString("case_ref"));
                item.put("customerName", rs.getString("customer_name"));
                return item;
            }, start, end, end, healerId);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> profile(UUID userId) {
        return jdbcTemplate.query("""
            SELECT h.id AS healer_id,h.display_name,h.active,u.email
            FROM auralife.healers h JOIN auralife.users u ON u.id=h.user_id WHERE u.id=?
            """,(rs,row)->Map.<String,Object>of("healerId",rs.getObject("healer_id",UUID.class),"displayName",rs.getString("display_name"),"active",rs.getBoolean("active"),"email",rs.getString("email"),"timezone",IndiaTime.ZONE_ID),userId)
            .stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.FORBIDDEN,"HEALER_PROFILE_NOT_FOUND","No healer profile is linked to this login."));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> assignedCases(UUID userId) {
        UUID healerId = healerRepository.findByUserId(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND", "No active healer profile is linked to this login."))
            .getId();
        return jdbcTemplate.query("""
            SELECT ce.id,ce.customer_id,ce.case_ref,ce.title,ce.status,ce.priority,ce.start_date,
                   CASE WHEN ce.healer_id=? THEN 'PRIMARY' ELSE 'SUPPORTING' END AS assignment_role,
                   (SELECT cah.status FROM auralife.case_assignment_history cah
                    WHERE cah.case_episode_id=ce.id AND cah.healer_id=? AND cah.unassigned_at IS NULL
                    ORDER BY cah.assigned_at DESC LIMIT 1) AS assignment_status,
                   c.full_name AS customer_name, wc.name AS category_name,p.slug AS package_name,
                   LEAST(18,COALESCE(NULLIF(p.session_count,0),18)) AS total_sessions,
                   (SELECT count(*) FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments ta ON ta.id=ts.appointment_id
                    WHERE ts.case_episode_id=ce.id AND ts.status='COMPLETED'
                      AND ta.booking_type<>'FREE_TRIAL') AS completed_sessions,
                   (SELECT min(cah.assigned_at) FROM auralife.case_assignment_history cah
                    WHERE cah.case_episode_id=ce.id AND cah.healer_id=? AND cah.unassigned_at IS NULL) AS assigned_at,
                   (SELECT max(ts.actual_end_at) FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments ta ON ta.id=ts.appointment_id
                    WHERE ts.case_episode_id=ce.id AND ts.status='COMPLETED'
                      AND ta.booking_type<>'FREE_TRIAL') AS last_session_at,
                   (SELECT min(a.scheduled_start_at) FROM auralife.appointments a
                    WHERE a.case_episode_id=ce.id AND a.healer_id=?
                      AND a.status IN ('CONFIRMED','RESCHEDULED') AND a.scheduled_start_at>=now()) AS next_session_at
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id = ce.customer_id
            LEFT JOIN auralife.wellness_categories wc ON wc.id = ce.wellness_category_id
            LEFT JOIN auralife.healing_plans hp ON hp.case_episode_id=ce.id
            LEFT JOIN auralife.programs p ON p.id=COALESCE(ce.program_id,hp.program_id)
            WHERE EXISTS (
              SELECT 1 FROM auralife.case_assignment_history cah
              WHERE cah.case_episode_id = ce.id
                AND cah.healer_id = ? AND cah.unassigned_at IS NULL
            )
            ORDER BY ce.updated_at DESC
            """, (rs, row) -> {
                Map<String, Object> item = new java.util.LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("customerId",rs.getObject("customer_id",UUID.class));
                item.put("caseRef", rs.getString("case_ref"));
                item.put("title", rs.getString("title"));
                item.put("status", rs.getString("status"));
                item.put("priority", rs.getString("priority"));
                item.put("startDate", rs.getObject("start_date", java.time.LocalDate.class));
                item.put("customerName", rs.getString("customer_name"));
                item.put("category", rs.getString("category_name"));
                item.put("packageName", rs.getString("package_name"));
                item.put("totalSessions", rs.getInt("total_sessions"));
                item.put("completedSessions", rs.getInt("completed_sessions"));
                item.put("remainingSessions", Math.max(0,rs.getInt("total_sessions")-rs.getInt("completed_sessions")));
                item.put("assignmentRole", rs.getString("assignment_role"));
                item.put("assignmentStatus", rs.getString("assignment_status"));
                item.put("assignmentDate", rs.getObject("assigned_at", OffsetDateTime.class));
                item.put("lastSessionAt", rs.getObject("last_session_at", OffsetDateTime.class));
                item.put("nextSessionAt", rs.getObject("next_session_at", OffsetDateTime.class));
                return item;
            }, healerId, healerId, healerId, healerId, healerId);
    }

    @Transactional
    public Map<String, Object> requestCaseReassignment(
        UUID caseId,
        CaseReassignmentRequest request,
        UUID userId
    ) {
        UUID healerId = healerRepository.findByUserId(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND", "No active healer profile is linked to this login."))
            .getId();
        Map<String, Object> assignment = jdbcTemplate.query("""
            SELECT cah.id, cah.status
            FROM auralife.case_assignment_history cah
            WHERE cah.case_episode_id = ? AND cah.healer_id = ?
              AND cah.unassigned_at IS NULL
            ORDER BY cah.assigned_at DESC
            LIMIT 1
            FOR UPDATE
            """, (rs, row) -> Map.<String, Object>of(
                "id", rs.getObject("id", UUID.class),
                "status", rs.getString("status")
            ), caseId, healerId).stream().findFirst().orElse(null);
        if (assignment == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "HEALER_ASSIGNMENT_NOT_FOUND",
                "This case is not currently assigned to you.");
        }
        String currentStatus = (String) assignment.get("status");
        if (!"ACTIVE".equals(currentStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "REASSIGNMENT_NOT_AVAILABLE",
                "Only an active case assignment can request reassignment.");
        }
        UUID assignmentId = (UUID) assignment.get("id");
        String reason = request.reason().trim();
        jdbcTemplate.update("""
            UPDATE auralife.case_assignment_history
            SET status = 'REASSIGNMENT_REQUESTED', reason = ?, updated_at = now()
            WHERE id = ?
            """, reason, assignmentId);
        jdbcTemplate.update("""
            INSERT INTO auralife.case_assignment_status_history(
                assignment_id, from_status, to_status, changed_by, reason
            ) VALUES (?, 'ACTIVE', 'REASSIGNMENT_REQUESTED', ?, ?)
            """, assignmentId, userId, reason);
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (actor_user_id, action, resource_type, resource_id)
            VALUES (?, 'HEALER_CASE_REASSIGNMENT_REQUESTED', 'CASE_ASSIGNMENT', ?)
            """, userId, assignmentId);
        jdbcTemplate.update("""
            INSERT INTO auralife.notifications(user_id, category, title, body, dedupe_key)
            SELECT DISTINCT ur.user_id, 'CASE_ASSIGNMENT', 'Healer reassignment requested',
                   'A healer requested reassignment for case ' || ce.case_ref || '.',
                   'case-assignment-request:' || ?
            FROM auralife.user_roles ur
            JOIN auralife.roles r ON r.id = ur.role_id
            JOIN auralife.case_episodes ce ON ce.id = ?
            WHERE r.code = 'ADMIN'
            ON CONFLICT (user_id, dedupe_key) DO NOTHING
            """, assignmentId, caseId);
        return Map.of("assignmentId", assignmentId, "status", "REASSIGNMENT_REQUESTED");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> assignedCustomers(UUID userId) {
        UUID healerId = healerRepository.findByUserId(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND", "No active healer profile is linked to this login."))
            .getId();
        return jdbcTemplate.query("""
            SELECT c.id, c.full_name,
                   '••••' || right(c.phone_e164,4) AS mobile,
                   count(DISTINCT ce.id) FILTER (
                     WHERE ce.status IN ('ACTIVE','REOPENED','MAINTENANCE')
                   ) AS active_cases,
                   max(ts.actual_end_at) AS last_session_at,
                   active_case.id AS active_case_id,
                   active_case.case_ref AS active_case_ref,
                   active_case.title AS active_case_name,
                   active_case.status AS case_status,
                   next_session.next_session_at
            FROM auralife.customers c
            JOIN auralife.case_episodes ce ON ce.customer_id = c.id
            JOIN auralife.case_assignment_history cah ON cah.case_episode_id = ce.id
                AND cah.healer_id = ? AND cah.unassigned_at IS NULL
            LEFT JOIN auralife.appointments a ON a.customer_id = c.id
                AND a.healer_id = ? AND a.case_episode_id = ce.id
            LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id AND ts.status='COMPLETED'
            LEFT JOIN LATERAL (
                   SELECT ce_active.id,ce_active.case_ref,ce_active.title,ce_active.status
                   FROM auralife.case_episodes ce_active
                    JOIN auralife.case_assignment_history cah_active
                      ON cah_active.case_episode_id=ce_active.id
                    WHERE ce_active.customer_id=c.id AND ce_active.status IN ('ACTIVE','REOPENED','MAINTENANCE')
                      AND cah_active.healer_id=? AND cah_active.unassigned_at IS NULL
                    ORDER BY ce_active.updated_at DESC LIMIT 1
            ) active_case ON true
            LEFT JOIN LATERAL (
                   SELECT min(next_a.scheduled_start_at) AS next_session_at
                    FROM auralife.appointments next_a
                    JOIN auralife.case_assignment_history cah_next
                      ON cah_next.case_episode_id=next_a.case_episode_id
                    WHERE next_a.customer_id=c.id AND next_a.healer_id=?
                      AND cah_next.healer_id=? AND cah_next.unassigned_at IS NULL
                      AND next_a.status IN ('CONFIRMED','RESCHEDULED')
                      AND next_a.scheduled_start_at>=now()
            ) next_session ON true
            GROUP BY c.id, c.full_name, c.phone_e164,active_case.id,active_case.case_ref,
                active_case.title,active_case.status,next_session.next_session_at
            ORDER BY c.full_name
            """, (rs, row) -> {
                Map<String, Object> item = new java.util.LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("name", rs.getString("full_name"));
                item.put("mobile", rs.getString("mobile"));
                item.put("activeCases", rs.getLong("active_cases"));
                item.put("lastSessionAt", rs.getObject("last_session_at", OffsetDateTime.class));
                item.put("activeCaseId", rs.getObject("active_case_id", UUID.class));
                item.put("activeCaseReference", rs.getString("active_case_ref"));
                item.put("activeCaseName", rs.getString("active_case_name"));
                item.put("caseStatus", rs.getString("case_status"));
                item.put("nextSessionAt", rs.getObject("next_session_at", OffsetDateTime.class));
                return item;
            }, healerId, healerId, healerId, healerId, healerId);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> customerProfile(UUID userId, UUID customerId) {
        UUID healerId = healerId(userId);
        Object summaryValue = customerCaseSummary(userId, customerId).get("totals");
        Map<String,Object> totals = new java.util.LinkedHashMap<>();
        if (summaryValue instanceof Map<?,?> source) {
            source.forEach((key,value) -> {
                if (key instanceof String text) totals.put(text, value);
            });
        }
        Map<String,Object> profile = jdbcTemplate.query("""
            SELECT c.id,c.full_name,'••••' || right(c.phone_e164,4) AS mobile
            FROM auralife.customers c
            WHERE c.id=?
            """, (rs,row) -> {
                Map<String,Object> item = new java.util.LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("fullName", rs.getString("full_name"));
                item.put("mobile", rs.getString("mobile"));
                return item;
            }, customerId).stream().findFirst().orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND,"CUSTOMER_NOT_FOUND","Customer was not found."));
        List<Map<String,Object>> customerCases = assignedCases(userId).stream()
            .filter(item -> customerId.equals(item.get("customerId"))).toList();
        List<Map<String,Object>> bookings = jdbcTemplate.query("""
            SELECT a.id,a.booking_reference,a.status,a.booking_type,a.session_type,
                   a.scheduled_start_at,a.scheduled_end_at,ce.case_ref,ce.title AS case_name
            FROM auralife.appointments a
            JOIN auralife.case_episodes ce ON ce.id=a.case_episode_id AND ce.customer_id=a.customer_id
            WHERE a.customer_id=? AND a.healer_id=?
              AND EXISTS (
                SELECT 1 FROM auralife.case_assignment_history cah
                WHERE cah.case_episode_id=ce.id AND cah.healer_id=? AND cah.unassigned_at IS NULL
              )
            ORDER BY a.scheduled_start_at DESC
            """, (rs,row) -> {
                Map<String,Object> item = new java.util.LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("bookingReference", rs.getString("booking_reference"));
                item.put("status", rs.getString("status"));
                item.put("bookingType", rs.getString("booking_type"));
                item.put("sessionType", rs.getString("session_type"));
                item.put("scheduledStartAt", rs.getObject("scheduled_start_at", OffsetDateTime.class));
                item.put("scheduledEndAt", rs.getObject("scheduled_end_at", OffsetDateTime.class));
                item.put("caseReference", rs.getString("case_ref"));
                item.put("caseName", rs.getString("case_name"));
                return item;
            }, customerId, healerId, healerId);
        List<Map<String,Object>> sessions = sessionHistory(userId, LocalDate.now(IndiaTime.ZONE).minusYears(5),
            LocalDate.now(IndiaTime.ZONE).plusDays(1), customerId, null, null);
        Map<String,Object> result = new java.util.LinkedHashMap<>();
        result.put("profile", profile);
        result.put("totals", totals);
        result.put("cases", customerCases);
        result.put("bookings", bookings);
        result.put("sessions", sessions);
        result.put("healerName", jdbcTemplate.queryForObject(
            "SELECT display_name FROM auralife.healers WHERE id=?", String.class, healerId));
        return result;
    }

    @Transactional
    public Map<String, Object> addAssignedCaseProgress(UUID userId, UUID caseId, CaseProgressNoteRequest request) {
        UUID healerId = healerRepository.findByUserId(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND", "No active healer profile is linked to this login."))
            .getId();
        Integer authorized = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM auralife.case_assignment_history
            WHERE case_episode_id = ? AND healer_id = ? AND unassigned_at IS NULL
            """, Integer.class, caseId, healerId);
        if (authorized == null || authorized == 0) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CASE_NOT_ASSIGNED",
                "This healer is not authorized to access the case.");
        }
        String noteType = org.springframework.util.StringUtils.hasText(request.noteType())
            ? request.noteType() : "PROGRESS";
        UUID noteId = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.case_notes(
              case_episode_id, author_id, note_type, content,
              shared_with_customer, session_observation)
            VALUES (?, ?, ?, ?, ?, ?)
            RETURNING id
            """, UUID.class, caseId, userId, noteType, request.content().trim(),
            request.sharedWithCustomer(), request.sessionObservation());
        jdbcTemplate.update("""
            INSERT INTO auralife.case_timeline(
              case_episode_id, event_type, title, description, actor_user_id,
              event_reference, source_type, source_id)
            VALUES (?, 'PROGRESS_UPDATE', 'Progress update',
                    'An authorized healer recorded a case progress update.', ?,
                    ?, 'CASE_NOTE', ?)
            ON CONFLICT DO NOTHING
            """, caseId, userId, "case:" + caseId + ":progress:" + noteId, noteId);
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (
                actor_user_id, actor_role, action, resource_type, resource_id,
                previous_value, new_value, operation_result, metadata)
            VALUES (?, 'HEALER', 'CASE_PROGRESS_NOTE_CREATED', 'CASE_EPISODE', ?, NULL,
                    jsonb_build_object('noteId', ?, 'noteType', ?,
                        'sharedWithCustomer', ?, 'sessionObservation', ?),
                    'SUCCESS', '{}'::jsonb)
            """, userId, caseId, noteId, noteType, request.sharedWithCustomer(), request.sessionObservation());
        return Map.of("id", noteId, "caseEpisodeId", caseId,
            "noteType", noteType, "sharedWithCustomer", request.sharedWithCustomer());
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> assignedDocuments(UUID userId) {
        return jdbcTemplate.query("""
            SELECT DISTINCT d.id,d.file_name,d.content_type,d.file_size,d.title,d.category,d.description,
              d.document_date,d.case_episode_id,ce.case_ref,d.therapy_session_id,d.version_number,d.created_at
            FROM auralife.case_documents d
            JOIN auralife.case_assignment_history cah ON cah.case_episode_id=d.case_episode_id AND cah.unassigned_at IS NULL
            JOIN auralife.healers h ON h.id=cah.healer_id AND h.user_id=?
            LEFT JOIN auralife.case_episodes ce ON ce.id=d.case_episode_id
            WHERE d.archived_at IS NULL ORDER BY d.created_at DESC
            """,(rs,row)->{Map<String,Object> m=new java.util.LinkedHashMap<>();m.put("id",rs.getObject("id",UUID.class));m.put("fileName",rs.getString("file_name"));m.put("contentType",rs.getString("content_type"));m.put("fileSize",rs.getLong("file_size"));m.put("title",rs.getString("title"));m.put("category",rs.getString("category"));m.put("description",rs.getString("description"));m.put("documentDate",rs.getObject("document_date",LocalDate.class));m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));m.put("caseRef",rs.getString("case_ref"));m.put("therapySessionId",rs.getObject("therapy_session_id",UUID.class));m.put("version",rs.getInt("version_number"));m.put("createdAt",rs.getObject("created_at",OffsetDateTime.class));return m;},userId);
    }

    @Transactional
    public Map<String,Object> assignedDocument(UUID userId,UUID documentId) {
        Map<String,Object> file=jdbcTemplate.query("""
            SELECT d.id,d.file_name,d.content_type,d.file_data
            FROM auralife.case_documents d
            JOIN auralife.case_assignment_history cah ON cah.case_episode_id=d.case_episode_id AND cah.unassigned_at IS NULL
            JOIN auralife.healers h ON h.id=cah.healer_id AND h.user_id=?
            WHERE d.id=? AND d.archived_at IS NULL
            """,(rs,row)->Map.<String,Object>of("id",rs.getObject("id",UUID.class),"fileName",rs.getString("file_name"),"contentType",rs.getString("content_type"),"fileData",rs.getBytes("file_data")),userId,documentId)
            .stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"DOCUMENT_NOT_FOUND","Assigned case document was not found."));
        jdbcTemplate.update("INSERT INTO auralife.audit_logs(actor_user_id,actor_role,action,resource_type,resource_id,operation_result,metadata) VALUES (?,'HEALER','DOCUMENT_DOWNLOADED','CASE_DOCUMENT',?,'SUCCESS','{}'::jsonb)",userId,documentId);
        return file;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> customerCaseSummary(UUID userId, UUID customerId) {
        UUID healerId = healerRepository.findByUserId(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND", "No active healer profile is linked to this login."))
            .getId();
        Integer customerCount = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.customers WHERE id = ?", Integer.class, customerId);
        if (customerCount == null || customerCount == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND", "Customer was not found.");
        }
        Map<String, Object> totals = jdbcTemplate.queryForMap("""
            SELECT
              count(*) FILTER (
                WHERE EXISTS (
                  SELECT 1 FROM auralife.case_assignment_history cah
                  WHERE cah.case_episode_id = ce.id
                    AND cah.healer_id = ? AND cah.unassigned_at IS NULL
                )
              )::bigint AS total,
              count(*) FILTER (
                WHERE ce.status IN ('ACTIVE','REOPENED','MAINTENANCE') AND EXISTS (
                  SELECT 1 FROM auralife.case_assignment_history cah
                  WHERE cah.case_episode_id = ce.id
                    AND cah.healer_id = ? AND cah.unassigned_at IS NULL
                )
              )::bigint AS active,
              count(*) FILTER (
                WHERE ce.status IN ('DRAFT', 'PENDING_REVIEW') AND EXISTS (
                  SELECT 1 FROM auralife.case_assignment_history cah
                  WHERE cah.case_episode_id = ce.id
                    AND cah.healer_id = ? AND cah.unassigned_at IS NULL
                )
              )::bigint AS pending,
              count(*) FILTER (
                WHERE ce.status = 'ON_HOLD' AND EXISTS (
                  SELECT 1 FROM auralife.case_assignment_history cah
                  WHERE cah.case_episode_id = ce.id
                    AND cah.healer_id = ? AND cah.unassigned_at IS NULL
                )
              )::bigint AS on_hold,
              count(*) FILTER (
                WHERE ce.status = 'COMPLETED' AND EXISTS (
                  SELECT 1 FROM auralife.case_assignment_history cah
                  WHERE cah.case_episode_id = ce.id
                    AND cah.healer_id = ? AND cah.unassigned_at IS NULL
                )
              )::bigint AS completed,
              count(*) FILTER (
                WHERE ce.status = 'CANCELLED' AND EXISTS (
                  SELECT 1 FROM auralife.case_assignment_history cah
                  WHERE cah.case_episode_id = ce.id
                    AND cah.healer_id = ? AND cah.unassigned_at IS NULL
                )
              )::bigint AS cancelled
            FROM auralife.case_episodes ce
            WHERE ce.customer_id = ?
            """, healerId, healerId, healerId, healerId, healerId, healerId, customerId);
        if (((Number)totals.get("total")).longValue()==0) {
            throw new ApiException(HttpStatus.FORBIDDEN,"CUSTOMER_NOT_ASSIGNED","This customer is not assigned to this healer.");
        }
        return Map.of("totals", totals);
    }

    @Transactional
    public Map<String,Object> linkSessionCase(UUID userId,UUID appointmentId,UUID caseId) {
        UUID healerId=healerId(userId);
        Map<String,Object> appointment=jdbcTemplate.query("""
            SELECT id,status,customer_id,case_episode_id
            FROM auralife.appointments WHERE id=? AND healer_id=? FOR UPDATE
            """,(rs,row)->{
                Map<String,Object> result=new java.util.LinkedHashMap<>();
                result.put("status",rs.getString("status"));result.put("customerId",rs.getObject("customer_id",UUID.class));
                result.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));return result;
            },appointmentId,healerId).stream().findFirst().orElseThrow(()->
                new ApiException(HttpStatus.FORBIDDEN,"SESSION_NOT_ASSIGNED","This booking is not assigned to this healer."));
        if(!List.of("CONFIRMED","RESCHEDULED").contains(appointment.get("status")))
            throw new ApiException(HttpStatus.CONFLICT,"SESSION_NOT_SCHEDULED","Only a confirmed assigned booking can be linked to a case.");
        UUID existingCase=(UUID)appointment.get("caseEpisodeId");
        if(existingCase!=null&&!existingCase.equals(caseId))
            throw new ApiException(HttpStatus.CONFLICT,"SESSION_CASE_ALREADY_LINKED","This booking is already linked to a different case.");
        List<Map<String,Object>> cases=jdbcTemplate.query("""
            SELECT id,case_ref,title FROM auralife.case_episodes
            WHERE id=? AND customer_id=? AND status IN ('ACTIVE','ON_HOLD','REOPENED')
            FOR UPDATE
            """,(rs,row)->{
                Map<String,Object> result=new java.util.LinkedHashMap<>();
                result.put("id",rs.getObject("id",UUID.class));result.put("caseRef",rs.getString("case_ref"));
                result.put("caseName",rs.getString("title"));return result;
            },caseId,appointment.get("customerId"));
        Integer assigned=jdbcTemplate.queryForObject("""
            SELECT count(*) FROM auralife.case_assignment_history
            WHERE case_episode_id=? AND healer_id=? AND unassigned_at IS NULL
            """,Integer.class,caseId,healerId);
        if(cases.isEmpty()||assigned==null||assigned==0)
            throw new ApiException(HttpStatus.FORBIDDEN,"CASE_NOT_ASSIGNED","Choose an active case for this customer that is assigned to you.");
        if(existingCase==null)
            jdbcTemplate.update("UPDATE auralife.appointments SET case_episode_id=?,updated_at=now() WHERE id=? AND case_episode_id IS NULL",caseId,appointmentId);
        auditHealer(userId,"SESSION_CASE_LINKED","APPOINTMENT",appointmentId,
            Map.of("caseEpisodeId",nullSafe(existingCase)),
            Map.of("caseEpisodeId",caseId,"caseRef",cases.get(0).get("caseRef")));
        Map<String,Object> linked=new java.util.LinkedHashMap<>();
        linked.put("appointmentId",appointmentId);linked.putAll(cases.get(0));return linked;
    }

    @Transactional
    public Map<String,Object> startSession(UUID userId,UUID appointmentId) {
        UUID healerId=healerId(userId);
        Map<String,Object> appointment=jdbcTemplate.query("""
            SELECT id,status,customer_id,case_episode_id,booking_type
            FROM auralife.appointments WHERE id=? AND healer_id=? FOR UPDATE
            """,(rs,row)->{
                Map<String,Object> m=new java.util.LinkedHashMap<>();
                m.put("status",rs.getString("status"));
                m.put("customerId",rs.getObject("customer_id",UUID.class));
                m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));
                m.put("bookingType",rs.getString("booking_type"));
                return m;
            },appointmentId,healerId).stream().findFirst()
            .orElseThrow(()->new ApiException(HttpStatus.FORBIDDEN,"SESSION_NOT_ASSIGNED","This session is not assigned to this healer."));
        String appointmentStatus=(String)appointment.get("status");
        if(!List.of("CONFIRMED","RESCHEDULED").contains(appointmentStatus))
            throw new ApiException(HttpStatus.CONFLICT,"SESSION_NOT_SCHEDULED","Only a confirmed assigned booking can be started.");
        UUID caseId=(UUID)appointment.get("caseEpisodeId");
        if(caseId==null)
            throw new ApiException(HttpStatus.CONFLICT,"SESSION_CASE_REQUIRED","Assign this booking to a healing case before starting its session.");
        boolean freeTrial="FREE_TRIAL".equals(appointment.get("bookingType"));
        List<UUID> lockedCase=jdbcTemplate.query("""
            SELECT id FROM auralife.case_episodes WHERE id=? AND customer_id=? FOR UPDATE
            """,(rs,row)->rs.getObject("id",UUID.class),caseId,appointment.get("customerId"));
        Integer validCase=jdbcTemplate.queryForObject("""
            SELECT count(*) FROM auralife.case_assignment_history
            WHERE case_episode_id=? AND healer_id=? AND unassigned_at IS NULL
            """,Integer.class,caseId,healerId);
        if(lockedCase.isEmpty()||(!freeTrial&&(validCase==null||validCase==0)))
            throw new ApiException(HttpStatus.FORBIDDEN,"CASE_NOT_ASSIGNED","This booking's case is not assigned to this healer.");
        int packageLimit=freeTrial?0:validateCaseSessionCapacity(caseId);

        Map<String,Object> prior=jdbcTemplate.query("""
            SELECT id,status,actual_start_at,case_episode_id,session_number
            FROM auralife.therapy_sessions WHERE appointment_id=? FOR UPDATE
            """,(rs,row)->{
                Map<String,Object> m=new java.util.LinkedHashMap<>();
                m.put("id",rs.getObject("id",UUID.class));
                m.put("status",rs.getString("status"));
                m.put("actualStartAt",rs.getObject("actual_start_at",OffsetDateTime.class));
                m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));
                m.put("sessionNumber",rs.getObject("session_number"));
                return m;
            },appointmentId).stream().findFirst().orElse(null);
        boolean wasNew=prior==null;
        if(wasNew) {
            Integer nextNumber=null;
            if(!freeTrial) {
                Integer count=jdbcTemplate.queryForObject("""
                    SELECT count(*) FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments a ON a.id=ts.appointment_id
                    WHERE ts.case_episode_id=? AND a.booking_type<>'FREE_TRIAL'
                    """,Integer.class,caseId);
                if(count!=null&&count>=18)
                    throw new ApiException(HttpStatus.CONFLICT,"CASE_SESSION_LIMIT_REACHED","The case has reached the maximum of 18 sessions.");
                nextNumber=jdbcTemplate.queryForObject("""
                    SELECT COALESCE(max(ts.session_number),0)+1
                    FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments a ON a.id=ts.appointment_id
                    WHERE ts.case_episode_id=? AND a.booking_type<>'FREE_TRIAL'
                    """,Integer.class,caseId);
                if(nextNumber==null||nextNumber>Math.min(18,packageLimit))
                    throw new ApiException(HttpStatus.CONFLICT,"CASE_SESSION_LIMIT_REACHED","The case has reached the maximum of 18 sessions.");
            }
            jdbcTemplate.update("""
                INSERT INTO auralife.therapy_sessions(appointment_id,case_episode_id,session_number,status,actual_start_at)
                VALUES (?,?,?,'IN_PROGRESS',?)
                """,appointmentId,caseId,nextNumber,OffsetDateTime.now(IndiaTime.ZONE));
        } else if (prior != null) {
            UUID existingCase=(UUID)prior.get("caseEpisodeId");
            if(existingCase!=null&&!existingCase.equals(caseId))
                throw new ApiException(HttpStatus.CONFLICT,"SESSION_CASE_MISMATCH","The session is linked to a different case.");
            String status=(String)prior.get("status");
            if("COMPLETED".equals(status))
                throw new ApiException(HttpStatus.CONFLICT,"SESSION_ALREADY_COMPLETED","This session is already complete.");
            if("MISSED".equals(status)||"CANCELLED".equals(status))
                throw new ApiException(HttpStatus.CONFLICT,"SESSION_CANNOT_START","This session is not available to start.");
            if(!List.of("SCHEDULED","RESCHEDULED","IN_PROGRESS").contains(status))
                throw new ApiException(HttpStatus.CONFLICT,"SESSION_NOT_SCHEDULED","This session cannot be started from its current status.");
            if(prior.get("sessionNumber")==null&&!freeTrial) {
                Integer count=jdbcTemplate.queryForObject(
                    """
                    SELECT count(*) FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments a ON a.id=ts.appointment_id
                    WHERE ts.case_episode_id=? AND a.booking_type<>'FREE_TRIAL'
                    """,
                    Integer.class,caseId);
                Integer nextNumber=jdbcTemplate.queryForObject(
                    """
                    SELECT COALESCE(max(ts.session_number),0)+1
                    FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments a ON a.id=ts.appointment_id
                    WHERE ts.case_episode_id=? AND a.booking_type<>'FREE_TRIAL'
                    """,
                    Integer.class,caseId);
                if((count!=null&&count>=18)||nextNumber==null||nextNumber>Math.min(18,packageLimit))
                    throw new ApiException(HttpStatus.CONFLICT,"CASE_SESSION_LIMIT_REACHED","The case has reached the maximum of 18 sessions.");
                jdbcTemplate.update("""
                    UPDATE auralife.therapy_sessions
                    SET case_episode_id=?,session_number=?,status='IN_PROGRESS',
                        actual_start_at=COALESCE(actual_start_at,?),updated_at=now()
                    WHERE id=?
                    """,caseId,nextNumber,OffsetDateTime.now(IndiaTime.ZONE),prior.get("id"));
            } else if(!"IN_PROGRESS".equals(status)) {
                jdbcTemplate.update("""
                    UPDATE auralife.therapy_sessions
                    SET status='IN_PROGRESS',actual_start_at=COALESCE(actual_start_at,?),updated_at=now()
                    WHERE id=?
                    """,OffsetDateTime.now(IndiaTime.ZONE),prior.get("id"));
            }
        }
        Map<String,Object> session=jdbcTemplate.query("""
            SELECT id,status,actual_start_at,session_number FROM auralife.therapy_sessions WHERE appointment_id=?
            """,(rs,row)->{
                Map<String,Object> m=new java.util.LinkedHashMap<>();
                m.put("id",rs.getObject("id",UUID.class));m.put("status",rs.getString("status"));
                m.put("actualStartAt",rs.getObject("actual_start_at",OffsetDateTime.class));
                m.put("sessionNumber",rs.getObject("session_number"));return m;
            },appointmentId).get(0);
        String previousStatus=prior==null?"NOT_STARTED":(String)prior.get("status");
        if(!"IN_PROGRESS".equals(previousStatus)) {
            Map<String,Object> auditNext=new java.util.LinkedHashMap<>();
            auditNext.put("status","IN_PROGRESS");
            auditNext.put("caseEpisodeId",caseId);
            auditNext.put("sessionNumber",session.get("sessionNumber"));
            auditHealer(userId,wasNew?"SESSION_CREATED_AND_STARTED":"SESSION_STARTED","THERAPY_SESSION",
                (UUID)session.get("id"),Map.of("status",previousStatus),
                auditNext);
        }
        session.put("appointmentId",appointmentId);
        return session;
    }

    @Transactional(readOnly=true)
    public Map<String,Object> sessionEntry(UUID userId,UUID appointmentId) {
        UUID healerId=healerId(userId);
        List<Map<String,Object>> sessions=jdbcTemplate.query("""
            SELECT ts.id,CASE WHEN ts.status='SCHEDULED' AND a.status='RESCHEDULED' THEN 'RESCHEDULED' ELSE ts.status END AS status,
                   ts.actual_start_at,ts.actual_end_at,ts.duration_minutes,
                   ts.session_number,ts.updated_at,a.customer_id,c.full_name AS customer_name,
                   a.id AS booking_id,a.case_episode_id,ce.case_ref,ce.title AS case_name,
                   ce.primary_wellness_concern,ce.primary_ailment,
                   a.trial_primary_concern,a.trial_special_instructions,
                   EXISTS (SELECT 1 FROM auralife.appointment_consents ac
                           WHERE ac.appointment_id=a.id AND ac.consent_type='PRIVACY') AS privacy_consent,
                   EXISTS (SELECT 1 FROM auralife.appointment_consents ac
                           WHERE ac.appointment_id=a.id AND ac.consent_type='WELLNESS_DISCLAIMER') AS wellness_disclaimer_consent,
                   a.booking_reference,COALESCE(ts.actual_start_at,a.scheduled_start_at,a.requested_start_at) AS session_date,
                   a.scheduled_start_at,a.session_type,a.booking_type,a.status AS booking_status,
                   COALESCE(a.duration_minutes,a.trial_duration_minutes) AS booking_duration_minutes,
                   COALESCE(a.trial_special_instructions,a.special_instructions) AS special_instructions,
                   h.display_name AS healer_name,
                   COALESCE(p.session_count,18) AS package_total,
                   (SELECT count(*) FROM auralife.therapy_sessions done
                    JOIN auralife.appointments done_a ON done_a.id=done.appointment_id
                    WHERE done.case_episode_id=ce.id AND done.status='COMPLETED'
                      AND done_a.booking_type<>'FREE_TRIAL') AS completed_sessions
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            JOIN auralife.customers c ON c.id=a.customer_id
            JOIN auralife.case_episodes ce ON ce.id=a.case_episode_id AND ce.customer_id=a.customer_id
            LEFT JOIN auralife.healing_plans hp ON hp.case_episode_id=ce.id
            LEFT JOIN auralife.programs p ON p.id=COALESCE(ce.program_id,hp.program_id)
            LEFT JOIN auralife.healers h ON h.id=a.healer_id
            WHERE a.id=? AND a.healer_id=? AND (a.booking_type='FREE_TRIAL' OR EXISTS (
              SELECT 1 FROM auralife.case_assignment_history cah
              WHERE cah.case_episode_id=ce.id AND cah.healer_id=? AND cah.unassigned_at IS NULL
            ))
            """,(rs,row)->{
                Map<String,Object> m=new java.util.LinkedHashMap<>();
                m.put("sessionId",rs.getObject("id",UUID.class));m.put("status",rs.getString("status"));
                m.put("actualStartAt",rs.getObject("actual_start_at",OffsetDateTime.class));
                m.put("actualEndAt",rs.getObject("actual_end_at",OffsetDateTime.class));
                m.put("durationMinutes",rs.getObject("duration_minutes"));m.put("sessionNumber",rs.getObject("session_number"));
                m.put("lastUpdated",rs.getObject("updated_at",OffsetDateTime.class));
                m.put("customerId",rs.getObject("customer_id",UUID.class));m.put("customerName",rs.getString("customer_name"));
                m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));m.put("caseRef",rs.getString("case_ref"));
                m.put("caseName",rs.getString("case_name"));m.put("bookingId",rs.getObject("booking_id",UUID.class));
                m.put("bookingReference",rs.getString("booking_reference"));
                m.put("bookingType",rs.getString("booking_type"));
                m.put("bookingStatus",rs.getString("booking_status"));
                m.put("bookingDurationMinutes",rs.getObject("booking_duration_minutes"));
                m.put("specialInstructions",rs.getString("special_instructions"));
                String trialConcern=rs.getString("trial_primary_concern");
                m.put("primaryConcern",trialConcern!=null?trialConcern:
                    rs.getString("primary_wellness_concern")==null
                        ?rs.getString("primary_ailment"):rs.getString("primary_wellness_concern"));
                m.put("privacyConsent",rs.getBoolean("privacy_consent"));
                m.put("wellnessDisclaimerConsent",rs.getBoolean("wellness_disclaimer_consent"));
                m.put("sessionDate",rs.getObject("session_date",OffsetDateTime.class));
                m.put("scheduledStartAt",rs.getObject("scheduled_start_at",OffsetDateTime.class));
                m.put("sessionType",rs.getString("session_type"));m.put("healerName",rs.getString("healer_name"));
                m.put("packageTotal",Math.min(18,rs.getInt("package_total")));
                m.put("completedSessions",rs.getInt("completed_sessions"));
                m.put("remainingSessions",Math.max(0,Math.min(18,rs.getInt("package_total"))-rs.getInt("completed_sessions")));
                return m;
            },appointmentId,healerId,healerId);
        if(sessions.isEmpty())throw new ApiException(HttpStatus.NOT_FOUND,"SESSION_NOT_FOUND","No session entry exists for this assigned appointment yet.");
        Map<String,Object> session=sessions.get(0);
        List<byte[]> payloads=jdbcTemplate.query("SELECT encrypted_payload FROM auralife.healer_session_entries WHERE therapy_session_id=?",(rs,row)->rs.getBytes(1),session.get("id"));
        session.put("entry",payloads.isEmpty()?Map.of():encryptedNotes.decrypt(payloads.get(0)));
        return session;
    }

    @Transactional
    public Map<String,Object> saveSessionEntry(UUID userId,UUID appointmentId,HealerSessionEntryRequest request) {
        UUID healerId=healerId(userId);
        Map<String,Object> session=jdbcTemplate.query("""
            SELECT ts.id,ts.status,ts.actual_start_at,ts.case_episode_id,a.status AS appointment_status,
                   a.customer_id,a.case_episode_id AS appointment_case_id,a.booking_type
            FROM auralife.therapy_sessions ts JOIN auralife.appointments a ON a.id=ts.appointment_id
            WHERE a.id=? AND a.healer_id=? FOR UPDATE OF ts,a
            """,(rs,row)->{
                Map<String,Object> m=new java.util.LinkedHashMap<>();m.put("id",rs.getObject("id",UUID.class));
                m.put("status",rs.getString("status"));m.put("actualStartAt",rs.getObject("actual_start_at",OffsetDateTime.class));
                m.put("appointmentStatus",rs.getString("appointment_status"));
                m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));
                m.put("appointmentCaseId",rs.getObject("appointment_case_id",UUID.class));
                m.put("bookingType",rs.getString("booking_type"));
                m.put("customerId",rs.getObject("customer_id",UUID.class));return m;
            },appointmentId,healerId)
            .stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.FORBIDDEN,"SESSION_NOT_ASSIGNED","This session is not assigned to this healer or has not been started."));
        String sessionStatus=(String)session.get("status");
        if("COMPLETED".equals(sessionStatus))throw new ApiException(HttpStatus.CONFLICT,"SESSION_ALREADY_COMPLETED","Completed session entries cannot be changed.");
        if(!"IN_PROGRESS".equals(sessionStatus))throw new ApiException(HttpStatus.CONFLICT,"SESSION_NOT_STARTED","Start this session before saving documentation.");
        UUID caseId=(UUID)session.get("caseEpisodeId");
        if(caseId==null||!caseId.equals(session.get("appointmentCaseId")))
            throw new ApiException(HttpStatus.CONFLICT,"SESSION_CASE_REQUIRED","This session is not linked to its booking's healing case.");
        List<UUID> lockedCase=jdbcTemplate.query("""
            SELECT id FROM auralife.case_episodes WHERE id=? AND customer_id=? FOR UPDATE
            """,(rs,row)->rs.getObject("id",UUID.class),caseId,session.get("customerId"));
        Integer authorized=jdbcTemplate.queryForObject("""
            SELECT count(*) FROM auralife.case_assignment_history
            WHERE case_episode_id=? AND healer_id=? AND unassigned_at IS NULL
            """,Integer.class,caseId,healerId);
        if(lockedCase.isEmpty()||(!"FREE_TRIAL".equals(session.get("bookingType"))
            && (authorized==null||authorized==0)))
            throw new ApiException(HttpStatus.FORBIDDEN,"CASE_NOT_ASSIGNED","This session's case is not assigned to this healer.");
        List<Map<String,Object>> progressMeasurements =
            validateProgressMeasurements(request.progressMeasurements());
        Map<String,Object> payload=sessionPayload(request.conditionBefore(),request.feedbackDuring(),
            request.techniquesPerformed(),request.areasAddressed(),request.observationsDuring(),
            request.conditionAfter(),request.healerNotes(),request.nextSessionRecommendations(),
            request.followUpRequired(), progressMeasurements);
        if("COMPLETED".equals(request.status())&&payload.values().stream()
            .noneMatch(value->value instanceof String text&&!text.isBlank()))
            throw new ApiException(HttpStatus.BAD_REQUEST,"SESSION_DOCUMENTATION_REQUIRED","Add session documentation before completing the session.");
        UUID sessionId=(UUID)session.get("id");
        List<Map<String,Object>> existingEntries=jdbcTemplate.query("""
            SELECT status,encrypted_payload FROM auralife.healer_session_entries
            WHERE therapy_session_id=? FOR UPDATE
            """,(rs,row)->{
                Map<String,Object> item=new java.util.LinkedHashMap<>();
                item.put("status",rs.getString("status"));
                item.put("encryptedPayload",rs.getBytes("encrypted_payload"));
                return item;
            },sessionId);
        Map<String,Object> existingEntry=existingEntries.stream().findFirst().orElse(null);
        String previousEntryStatus=existingEntry==null?null:(String)existingEntry.get("status");
        Map<String,Object> previousPayload=existingEntry==null?Map.of()
            :encryptedNotes.decrypt((byte[])existingEntry.get("encryptedPayload"));
        List<String> changedFields=changedSessionFields(previousPayload,payload);
        byte[] encrypted=encryptedNotes.encrypt(payload);
        if("COMPLETED".equals(request.status()))validatePackageSessionCompletion(appointmentId,caseId);
        jdbcTemplate.update("""
            INSERT INTO auralife.healer_session_entries(therapy_session_id,encrypted_payload,encryption_key_version,status,created_by)
            VALUES (?,?,'AES-GCM-1',?,?)
            ON CONFLICT (therapy_session_id) DO UPDATE SET encrypted_payload=EXCLUDED.encrypted_payload,
                encryption_key_version=EXCLUDED.encryption_key_version,status=EXCLUDED.status,updated_at=now()
            """,sessionId,encrypted,request.status(),userId);
        if("COMPLETED".equals(request.status())) {
            OffsetDateTime ended=OffsetDateTime.now(IndiaTime.ZONE);
            jdbcTemplate.update("""
                UPDATE auralife.therapy_sessions
                SET status='COMPLETED',actual_start_at=COALESCE(actual_start_at,?),
                    actual_end_at=?,duration_minutes=GREATEST(
                        1,EXTRACT(EPOCH FROM (? - COALESCE(actual_start_at,?)))/60
                    )::smallint,updated_at=now()
                WHERE id=? AND status='IN_PROGRESS'
                """,ended,ended,ended,ended,sessionId);
            String appointmentStatus=(String)session.get("appointmentStatus");
            jdbcTemplate.update("UPDATE auralife.appointments SET status='COMPLETED',updated_at=now() WHERE id=? AND status IN ('CONFIRMED','RESCHEDULED')",appointmentId);
            if(List.of("CONFIRMED","RESCHEDULED").contains(appointmentStatus))jdbcTemplate.update("INSERT INTO auralife.appointment_status_history(appointment_id,previous_status,new_status,changed_by) VALUES (?,?,'COMPLETED',?)",appointmentId,appointmentStatus,userId);
            jdbcTemplate.update("UPDATE auralife.healing_plan_sessions SET status='COMPLETED',updated_at=now() WHERE appointment_id=? AND status IN ('SCHEDULED','RESCHEDULED')",appointmentId);
            jdbcTemplate.update("UPDATE auralife.case_episodes SET updated_at=now() WHERE id=?",caseId);
            jdbcTemplate.update("""
                INSERT INTO auralife.case_timeline(
                  case_episode_id,event_type,title,description,actor_user_id,
                  event_reference,source_type,source_id)
                VALUES (?,'SESSION_COMPLETED','Healing session completed',
                    'A completed session was added to case progress.',?,
                    ?, 'APPOINTMENT', ?)
                ON CONFLICT DO NOTHING
                """,caseId,userId,"session:" + appointmentId + ":completed",appointmentId);
            recordSessionProgress(caseId, sessionId, userId, request,
                progressMeasurements);
        }
        auditHealer(userId,"SESSION_ENTRY_"+request.status(),"THERAPY_SESSION",sessionId,
            Map.of("sessionStatus","IN_PROGRESS",
                "entryStatus",previousEntryStatus==null?"NOT_SAVED":previousEntryStatus),
            Map.of("sessionStatus","COMPLETED".equals(request.status())?"COMPLETED":"IN_PROGRESS",
                "entryStatus",request.status(),"changedFields",changedFields));
        return Map.of("therapySessionId",sessionId,"appointmentId",appointmentId,"status",request.status());
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> sessionHistory(UUID userId,LocalDate from,LocalDate to,
        UUID customerId,UUID caseId,String status) {
        UUID healerId=healerId(userId); LocalDate start=from==null?LocalDate.now(IndiaTime.ZONE).minusDays(90):from;
        LocalDate end=to==null?LocalDate.now(IndiaTime.ZONE):to;
        if(end.isBefore(start))
            throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_SESSION_HISTORY_RANGE","The end date must be on or after the start date.");
        String statusFilter=status==null||status.isBlank()?null:status.trim().toUpperCase(java.util.Locale.ROOT);
        if(statusFilter!=null&&!List.of("SCHEDULED","RESCHEDULED","IN_PROGRESS","COMPLETED","MISSED","CANCELLED").contains(statusFilter))
            throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_SESSION_STATUS","Choose a supported session status.");
        return jdbcTemplate.query("""
            SELECT ts.id AS session_id,a.id AS appointment_id,a.booking_reference,a.booking_type,
                a.customer_id,c.full_name AS customer_name,a.case_episode_id,ce.case_ref,ce.title AS case_name,
                ts.session_number,COALESCE(a.session_type,'DISTANCE') AS session_type,
                CASE WHEN ts.status='SCHEDULED' AND a.status='RESCHEDULED' THEN 'RESCHEDULED' ELSE ts.status END AS session_status,
                COALESCE(ts.actual_start_at,a.scheduled_start_at,a.requested_start_at) AS session_date,
                ts.actual_start_at,ts.actual_end_at,ts.duration_minutes,ts.updated_at,h.display_name AS healer_name
            FROM auralife.therapy_sessions ts JOIN auralife.appointments a ON a.id=ts.appointment_id
              JOIN auralife.customers c ON c.id=a.customer_id
              JOIN auralife.case_episodes ce ON ce.id=a.case_episode_id AND ce.customer_id=a.customer_id
              LEFT JOIN auralife.healers h ON h.id=a.healer_id
            WHERE a.healer_id=? AND COALESCE(ts.actual_start_at,a.scheduled_start_at,a.requested_start_at) >= ?
              AND COALESCE(ts.actual_start_at,a.scheduled_start_at,a.requested_start_at) < ?
              AND (a.booking_type='FREE_TRIAL' OR EXISTS (
                SELECT 1 FROM auralife.case_assignment_history cah
                WHERE cah.case_episode_id=ce.id AND cah.healer_id=? AND cah.unassigned_at IS NULL
              ))
              AND (?::uuid IS NULL OR a.customer_id=?)
              AND (?::uuid IS NULL OR a.case_episode_id=?)
              AND (?::varchar IS NULL OR (CASE WHEN ts.status='SCHEDULED' AND a.status='RESCHEDULED' THEN 'RESCHEDULED' ELSE ts.status END)=?)
            ORDER BY COALESCE(ts.actual_start_at,a.scheduled_start_at,a.requested_start_at) DESC
            """,(rs,row)->{
                Map<String,Object> m=new java.util.LinkedHashMap<>();
                m.put("sessionId",rs.getObject("session_id",UUID.class));m.put("appointmentId",rs.getObject("appointment_id",UUID.class));
                m.put("bookingReference",rs.getString("booking_reference"));m.put("customerId",rs.getObject("customer_id",UUID.class));
                m.put("bookingType",rs.getString("booking_type"));m.put("customerId",rs.getObject("customer_id",UUID.class));
                m.put("customerName",rs.getString("customer_name"));m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));
                m.put("caseRef",rs.getString("case_ref"));m.put("caseName",rs.getString("case_name"));
                m.put("sessionNumber",rs.getObject("session_number"));m.put("sessionType",rs.getString("session_type"));
                m.put("status",rs.getString("session_status"));m.put("sessionDate",rs.getObject("session_date",OffsetDateTime.class));
                m.put("actualStartAt",rs.getObject("actual_start_at",OffsetDateTime.class));
                m.put("actualEndAt",rs.getObject("actual_end_at",OffsetDateTime.class));
                m.put("durationMinutes",rs.getObject("duration_minutes"));
                m.put("lastUpdated",rs.getObject("updated_at",OffsetDateTime.class));m.put("healerName",rs.getString("healer_name"));
                return m;
            },healerId,start.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime(),
            end.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime(),healerId,
            customerId,customerId,caseId,caseId,statusFilter,statusFilter);
    }

    @Transactional
    public Map<String,Object> createFollowUp(UUID userId,HealerFollowUpRequest request) {
        UUID healerId=healerId(userId);
        Map<String,Object> caseRow=jdbcTemplate.query("""
            SELECT ce.customer_id FROM auralife.case_episodes ce JOIN auralife.case_assignment_history cah ON cah.case_episode_id=ce.id
            WHERE ce.id=? AND cah.healer_id=? AND cah.unassigned_at IS NULL
            """,(rs,row)->Map.<String,Object>of("customerId",rs.getObject("customer_id",UUID.class)),request.caseEpisodeId(),healerId).stream().findFirst()
            .orElseThrow(()->new ApiException(HttpStatus.FORBIDDEN,"CASE_NOT_ASSIGNED","This case is not assigned to this healer."));
        Map<String,Object> payload=new java.util.LinkedHashMap<>();payload.put("customerFeedback",request.customerFeedback()==null?"":request.customerFeedback().trim());payload.put("nextSessionRecommendations",request.nextSessionRecommendations()==null?"":request.nextSessionRecommendations().trim());payload.put("notes",request.notes()==null?"":request.notes().trim());
        UUID id=jdbcTemplate.queryForObject("""
            INSERT INTO auralife.healer_follow_ups(case_episode_id,customer_id,healer_user_id,follow_up_date,encrypted_payload,encryption_key_version)
            VALUES (?,?,?,?,?,'AES-GCM-1') RETURNING id
            """,UUID.class,request.caseEpisodeId(),caseRow.get("customerId"),userId,request.followUpDate(),encryptedNotes.encrypt(payload));
        jdbcTemplate.update("INSERT INTO auralife.notifications(user_id,category,title,body) VALUES (?,'FOLLOW_UP_CREATED','Follow-up reminder scheduled','A customer follow-up is scheduled.')",userId);
        auditHealer(userId,"FOLLOW_UP_CREATED","HEALER_FOLLOW_UP",id,null,Map.of("caseEpisodeId",request.caseEpisodeId(),"followUpDate",request.followUpDate()));
        return Map.of("id",id,"caseEpisodeId",request.caseEpisodeId(),"followUpDate",request.followUpDate(),"status","PENDING");
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> followUps(UUID userId,boolean pendingOnly) {
        UUID healerId=healerId(userId);
        String filter=pendingOnly?" AND f.status='PENDING'":"";
        return jdbcTemplate.query("""
            SELECT f.id,f.case_episode_id,f.customer_id,c.full_name AS customer_name,f.follow_up_date,f.encrypted_payload,f.status,f.created_at,f.completed_at
            FROM auralife.healer_follow_ups f JOIN auralife.customers c ON c.id=f.customer_id
            JOIN auralife.case_assignment_history cah ON cah.case_episode_id=f.case_episode_id AND cah.healer_id=? AND cah.unassigned_at IS NULL
            WHERE f.healer_user_id=?
            """+filter+" ORDER BY f.follow_up_date,f.created_at DESC",(rs,row)->{
                Map<String,Object> m=new java.util.LinkedHashMap<>();m.put("id",rs.getObject("id",UUID.class));m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));m.put("customerId",rs.getObject("customer_id",UUID.class));m.put("customerName",rs.getString("customer_name"));m.put("followUpDate",rs.getObject("follow_up_date",LocalDate.class));m.put("status",rs.getString("status"));m.put("createdAt",rs.getObject("created_at",OffsetDateTime.class));m.put("completedAt",rs.getObject("completed_at",OffsetDateTime.class));m.putAll(encryptedNotes.decrypt(rs.getBytes("encrypted_payload")));return m;
            },healerId,userId);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> followUpCounts(UUID userId) {
        UUID healerId=healerId(userId);
        return jdbcTemplate.queryForMap("""
            SELECT count(*) FILTER(WHERE f.status='PENDING') AS pending,
              count(*) FILTER(WHERE f.status='PENDING' AND f.follow_up_date<current_date) AS overdue,
              count(*) FILTER(WHERE f.status='PENDING' AND f.follow_up_date>=current_date) AS upcoming
            FROM auralife.healer_follow_ups f JOIN auralife.case_assignment_history cah
              ON cah.case_episode_id=f.case_episode_id AND cah.healer_id=? AND cah.unassigned_at IS NULL
            WHERE f.healer_user_id=?
            """,healerId,userId);
    }

    @Transactional
    public Map<String,Object> completeFollowUp(UUID userId,UUID followUpId) {
        UUID healerId=healerId(userId);
        Map<String,Object> row=jdbcTemplate.query("""
            SELECT f.status FROM auralife.healer_follow_ups f JOIN auralife.case_assignment_history cah ON cah.case_episode_id=f.case_episode_id
            WHERE f.id=? AND f.healer_user_id=? AND cah.healer_id=? AND cah.unassigned_at IS NULL FOR UPDATE OF f
            """,(rs,r)->Map.<String,Object>of("status",rs.getString("status")),followUpId,userId,healerId).stream().findFirst()
            .orElseThrow(()->new ApiException(HttpStatus.FORBIDDEN,"FOLLOW_UP_NOT_ASSIGNED","This follow-up is not available to this healer."));
        if(!"PENDING".equals(row.get("status")))throw new ApiException(HttpStatus.CONFLICT,"FOLLOW_UP_ALREADY_CLOSED","Follow-up is already closed.");
        jdbcTemplate.update("UPDATE auralife.healer_follow_ups SET status='COMPLETED',completed_at=now(),updated_at=now() WHERE id=?",followUpId);
        auditHealer(userId,"FOLLOW_UP_COMPLETED","HEALER_FOLLOW_UP",followUpId,Map.of("status","PENDING"),Map.of("status","COMPLETED"));
        return Map.of("id",followUpId,"status","COMPLETED");
    }

    @Transactional
    @Scheduled(cron="${app.notifications.followup-reminder-cron:0 0 8 * * *}",zone="Asia/Kolkata")
    public void createDueFollowUpReminders() {
        jdbcTemplate.update("""
            WITH due AS (
              SELECT id,healer_user_id FROM auralife.healer_follow_ups
              WHERE status='PENDING' AND reminder_sent_at IS NULL AND follow_up_date<=? FOR UPDATE SKIP LOCKED
            ), inserted AS (
              INSERT INTO auralife.notifications(user_id,category,title,body)
              SELECT healer_user_id,'FOLLOW_UP_REMINDER','Follow-up due','A customer follow-up is due today or overdue.' FROM due
              RETURNING user_id
            )
            UPDATE auralife.healer_follow_ups f SET reminder_sent_at=now(),updated_at=now()
            FROM due WHERE f.id=due.id
            """,LocalDate.now(IndiaTime.ZONE));
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> notifications(UUID userId) {
        return jdbcTemplate.query("SELECT id,category,title,body,read_at,created_at FROM auralife.notifications WHERE user_id=? ORDER BY created_at DESC LIMIT 100",
            (rs,row)->{Map<String,Object> m=new java.util.LinkedHashMap<>();m.put("id",rs.getObject("id",UUID.class));m.put("category",rs.getString("category"));m.put("title",rs.getString("title"));m.put("body",rs.getString("body"));m.put("readAt",rs.getObject("read_at",OffsetDateTime.class));m.put("createdAt",rs.getObject("created_at",OffsetDateTime.class));return m;},userId);
    }

    @Transactional(readOnly=true)
    public long unreadNotificationCount(UUID userId) {
        Long count=jdbcTemplate.queryForObject("SELECT count(*) FROM auralife.notifications WHERE user_id=? AND read_at IS NULL",Long.class,userId);
        return count==null?0:count;
    }

    @Transactional
    public void markNotificationRead(UUID userId,UUID notificationId) {
        int updated=jdbcTemplate.update("UPDATE auralife.notifications SET read_at=COALESCE(read_at,now()) WHERE id=? AND user_id=?",notificationId,userId);
        if(updated==0)throw new ApiException(HttpStatus.NOT_FOUND,"NOTIFICATION_NOT_FOUND","Notification was not found.");
    }

    private UUID healerId(UUID userId) {
        return healerRepository.findByUserId(userId).orElseThrow(()->new ApiException(HttpStatus.FORBIDDEN,"HEALER_PROFILE_NOT_FOUND","No active healer profile is linked to this login.")).getId();
    }

    private void auditHealer(UUID userId,String action,String module,UUID id,Map<String,?> previous,Map<String,?> next) {
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs(actor_user_id,actor_role,action,resource_type,resource_id,previous_value,new_value,operation_result,metadata)
            VALUES (?,'HEALER',?,?,?,?::jsonb,?::jsonb,'SUCCESS','{}'::jsonb)
            """,userId,action,module,id,previous==null?null:json(previous),next==null?null:json(next));
    }

    private List<String> changedSessionFields(Map<String,Object> previous,Map<String,Object> next) {
        java.util.Set<String> fields=new java.util.TreeSet<>();
        fields.addAll(previous.keySet());
        fields.addAll(next.keySet());
        fields.removeIf(field->java.util.Objects.deepEquals(previous.get(field),next.get(field)));
        return List.copyOf(fields);
    }
    private void validatePackageSessionCompletion(UUID appointmentId,UUID caseId) {
        String bookingType=jdbcTemplate.queryForObject(
            "SELECT booking_type FROM auralife.appointments WHERE id=?",String.class,appointmentId);
        if("FREE_TRIAL".equals(bookingType)) return;
        Map<String,Object> caseProgress=jdbcTemplate.queryForMap("""
            SELECT COALESCE(NULLIF(p.session_count,0),18) AS package_limit,
                (SELECT count(*) FROM auralife.therapy_sessions done
                 JOIN auralife.appointments a ON a.id=done.appointment_id
                 WHERE done.case_episode_id=ce.id AND done.status='COMPLETED'
                   AND a.booking_type<>'FREE_TRIAL') AS completed
            FROM auralife.case_episodes ce
            LEFT JOIN auralife.healing_plans hp ON hp.case_episode_id=ce.id
            LEFT JOIN auralife.programs p ON p.id=COALESCE(ce.program_id,hp.program_id)
            WHERE ce.id=?
            """,caseId);
        int packageLimit=Math.min(18,((Number)caseProgress.get("package_limit")).intValue());
        long caseCompleted=((Number)caseProgress.get("completed")).longValue();
        if(caseCompleted>=packageLimit)
            throw new ApiException(HttpStatus.CONFLICT,"PACKAGE_SESSION_LIMIT_REACHED","The purchased package session limit has been reached.");
        List<Map<String,Object>> rows=jdbcTemplate.query("""
            SELECT hps.plan_id,hps.status,p.session_count,
              (SELECT count(*) FROM auralife.healing_plan_sessions used WHERE used.plan_id=hps.plan_id AND used.status='COMPLETED') AS completed
            FROM auralife.healing_plan_sessions hps JOIN auralife.healing_plans hp ON hp.id=hps.plan_id
              JOIN auralife.programs p ON p.id=hp.program_id
            WHERE hps.appointment_id=? FOR UPDATE OF hps
            """,(rs,row)->{Map<String,Object> m=new java.util.LinkedHashMap<>();m.put("planId",rs.getObject("plan_id",UUID.class));m.put("status",rs.getString("status"));m.put("limit",rs.getObject("session_count"));m.put("completed",rs.getLong("completed"));return m;},appointmentId);
        if(rows.isEmpty())return;
        Map<String,Object> packageSession=rows.get(0);
        if(!List.of("SCHEDULED","RESCHEDULED").contains(packageSession.get("status")))
            throw new ApiException(HttpStatus.CONFLICT,"PACKAGE_SESSION_NOT_SCHEDULED","This package session is not in a completable scheduled state.");
        Object cap=packageSession.get("limit");long completed=(Long)packageSession.get("completed");
        if(cap instanceof Number number&&number.intValue()>0&&completed>=Math.min(18,number.intValue()))
            throw new ApiException(HttpStatus.CONFLICT,"PACKAGE_SESSION_LIMIT_REACHED","The package session limit has been reached.");
    }

    private Map<String,Object> sessionPayload(String conditionBefore,String feedbackDuring,
        String techniquesPerformed,String areasAddressed,String observationsDuring,String conditionAfter,
        String healerNotes,String recommendations,Boolean followUpRequired,
        List<Map<String,Object>> progressMeasurements) {
        Map<String,Object> payload=new java.util.LinkedHashMap<>();
        payload.put("conditionBefore",conditionBefore==null?"":conditionBefore);
        payload.put("feedbackDuring",feedbackDuring==null?"":feedbackDuring);
        payload.put("techniquesPerformed",techniquesPerformed==null?"":techniquesPerformed);
        payload.put("areasAddressed",areasAddressed==null?"":areasAddressed);
        payload.put("observationsDuring",observationsDuring==null?"":observationsDuring);
        payload.put("conditionAfter",conditionAfter==null?"":conditionAfter);
        payload.put("healerNotes",healerNotes==null?"":healerNotes);
        payload.put("nextSessionRecommendations",recommendations==null?"":recommendations);
        payload.put("followUpRequired",Boolean.TRUE.equals(followUpRequired));
        payload.put("progressMeasurements",progressMeasurements);
        return payload;
    }

    private List<Map<String,Object>> validateProgressMeasurements(
        List<Map<String,Object>> measurements) {
        if (measurements == null) return List.of();
        java.util.Set<String> allowedKeys = java.util.Set.of(
            "symptomSeverity", "physicalComfort", "emotionalWellbeing",
            "sleepQuality", "energyLevel", "stressLevel");
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Map<String,Object> metric : measurements) {
            if (metric == null || !(metric.get("metricKey") instanceof String key)
                || !allowedKeys.contains(key) || !seen.add(key)
                || !(metric.get("value") instanceof Number value)
                || !Double.isFinite(value.doubleValue())
                || value.doubleValue() < 0 || value.doubleValue() > 10
                || !(metric.get("scale") instanceof Map<?,?> scale)
                || !(scale.get("min") instanceof Number minimum)
                || minimum.doubleValue() != 0
                || !(scale.get("max") instanceof Number maximum)
                || maximum.doubleValue() != 10
                || !"CUSTOMER".equals(metric.get("reporter"))
                || !validProgressMetricDefinition(metric, key)) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                    "INVALID_PROGRESS_MEASUREMENT",
                    "Each session progress score must be between 0 and 10.");
            }
        }
        return measurements;
    }

    private boolean validProgressMetricDefinition(Map<String,Object> metric, String key) {
        return switch (key) {
            case "symptomSeverity" -> "SYMPTOM".equals(metric.get("category"))
                && "LOWER_IS_BETTER".equals(metric.get("direction"));
            case "physicalComfort", "emotionalWellbeing", "sleepQuality", "energyLevel" ->
                "WELLBEING".equals(metric.get("category"))
                    && "HIGHER_IS_BETTER".equals(metric.get("direction"));
            case "stressLevel" -> "SYMPTOM".equals(metric.get("category"))
                && "LOWER_IS_BETTER".equals(metric.get("direction"));
            default -> false;
        };
    }

    private void recordSessionProgress(UUID caseId, UUID sessionId, UUID healerUserId,
        HealerSessionEntryRequest request, List<Map<String,Object>> measurements) {
        java.util.Set<String> completedMetrics = measurements.stream()
            .map(metric -> String.valueOf(metric.get("metricKey")))
            .collect(java.util.stream.Collectors.toSet());
        Map<String,Object> payload = new java.util.LinkedHashMap<>();
        payload.put("progressPending", completedMetrics.size() < 6);
        payload.put("customerReportedExperience", request.conditionAfter());
        payload.put("symptomChanges", request.conditionAfter());
        payload.put("customerFeedback", request.feedbackDuring());
        payload.put("practitionerObservations", request.observationsDuring());
        payload.put("followUpRequirements", request.nextSessionRecommendations());
        payload.put("measurements", measurements);
        payload.put("customerVisibleMetrics", List.of());
        int updated = jdbcTemplate.update("""
            UPDATE auralife.case_notes
            SET content='Progress assessment captured from the completed session entry.',
                progress_payload=progress_payload || ?::jsonb,
                recorded_at=COALESCE(
                    (SELECT actual_end_at FROM auralife.therapy_sessions WHERE id=?), now()),
                updated_at=now()
            WHERE case_episode_id=? AND therapy_session_id=?
              AND entry_type='SESSION_UPDATE' AND is_current=true
              AND progress_payload->>'progressPending'='true'
            """, json(payload), sessionId, caseId, sessionId);
        if (updated > 0) {
            UUID progressEntryId = jdbcTemplate.queryForObject("""
                SELECT id FROM auralife.case_notes
                WHERE case_episode_id=? AND therapy_session_id=?
                  AND entry_type='SESSION_UPDATE' AND is_current=true
                """, UUID.class, caseId, sessionId);
            auditHealer(healerUserId, "SESSION_PROGRESS_CAPTURED", "CASE_NOTE",
                progressEntryId, Map.of("progressPending", true),
                Map.of("progressPending", completedMetrics.size() < 6,
                    "therapySessionId", sessionId));
        }
    }

    private Object nullSafe(Object value) {
        return value==null?"UNLINKED":value;
    }

    private int validateCaseSessionCapacity(UUID caseId) {
        Map<String,Object> progress=jdbcTemplate.queryForMap("""
            SELECT COALESCE(NULLIF(p.session_count,0),18) AS package_limit,
                (SELECT count(*) FROM auralife.therapy_sessions ts
                 JOIN auralife.appointments a ON a.id=ts.appointment_id
                 WHERE ts.case_episode_id=ce.id AND ts.status='COMPLETED'
                   AND a.booking_type<>'FREE_TRIAL') AS completed
            FROM auralife.case_episodes ce
            LEFT JOIN auralife.healing_plans hp ON hp.case_episode_id=ce.id
            LEFT JOIN auralife.programs p ON p.id=COALESCE(ce.program_id,hp.program_id)
            WHERE ce.id=?
            """,caseId);
        int cap=Math.min(18,((Number)progress.get("package_limit")).intValue());
        if(((Number)progress.get("completed")).intValue()>=cap)
            throw new ApiException(HttpStatus.CONFLICT,"PACKAGE_SESSION_LIMIT_REACHED","The purchased package session limit has been reached.");
        return cap;
    }
    private String json(Map<String,?> value) {
        try { return new tools.jackson.databind.ObjectMapper().writeValueAsString(value); }
        catch (tools.jackson.core.JacksonException exception) { throw new IllegalArgumentException("Audit data could not be serialized.",exception); }
    }
}
