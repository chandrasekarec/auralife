package com.auralife.api.service;

import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeadPractitionerService {
    private final JdbcTemplate jdbc;

    public LeadPractitionerService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard(String search, LocalDate requestedDate) {
        LocalDate date = requestedDate == null ? LocalDate.now(IndiaTime.ZONE) : requestedDate;
        String term = search == null ? "" : search.trim();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", date);
        result.put("summary", jdbc.queryForMap("""
            SELECT
              (SELECT count(DISTINCT ce.customer_id) FROM auralife.case_episodes ce
                WHERE ce.status = 'ACTIVE') AS active_customers,
              (SELECT count(*) FROM auralife.case_episodes ce WHERE ce.status = 'ACTIVE') AS active_cases,
              (SELECT count(DISTINCT ce.healer_id) FROM auralife.case_episodes ce
                JOIN auralife.healers h ON h.id = ce.healer_id AND h.active = true
                WHERE ce.status = 'ACTIVE') AS assigned_healers,
              (SELECT count(*) FROM auralife.appointments a
                WHERE a.scheduled_start_at >= ? AND a.scheduled_start_at < ?
                  AND a.status NOT IN ('CANCELLED', 'REJECTED')) AS scheduled_sessions,
              (SELECT count(*) FROM auralife.therapy_sessions ts
                WHERE ts.status = 'COMPLETED' AND ts.actual_end_at >= ? AND ts.actual_end_at < ?) AS completed_sessions,
              (SELECT count(*) FROM auralife.appointments a
                LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
                WHERE a.scheduled_start_at >= ? AND a.scheduled_start_at < ?
                  AND a.status NOT IN ('CANCELLED', 'REJECTED', 'NO_SHOW')
                  AND COALESCE(ts.status, 'SCHEDULED') IN ('SCHEDULED', 'IN_PROGRESS')) AS pending_sessions,
              (SELECT count(*) FROM auralife.appointments a
                LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
                WHERE a.scheduled_start_at >= ? AND a.scheduled_start_at < ?
                  AND (a.status = 'NO_SHOW' OR ts.status = 'MISSED')) AS missed_sessions,
              (SELECT count(*) FROM auralife.appointments a
                LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
                WHERE a.scheduled_start_at >= ? AND a.scheduled_start_at < ?
                  AND (a.status = 'RESCHEDULED' OR ts.status = 'RESCHEDULED')) AS rescheduled_sessions,
              (SELECT count(*) FROM auralife.case_episodes ce
                WHERE ce.status = 'ACTIVE' AND (
                  ce.healer_id IS NULL OR (
                    ce.start_date < (now() AT TIME ZONE 'Asia/Kolkata')::date - 30
                    AND
                    NOT EXISTS (SELECT 1 FROM auralife.appointments a
                      JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
                      WHERE a.case_episode_id = ce.id AND ts.status = 'COMPLETED'
                        AND ts.actual_end_at >= now() - interval '30 days')
                    AND NOT EXISTS (SELECT 1 FROM auralife.appointments a
                      WHERE a.case_episode_id = ce.id AND a.scheduled_start_at >= now()
                        AND a.status IN ('CONFIRMED', 'RESCHEDULED'))
                  )
                )) AS cases_requiring_attention
            """,
            dayStart(date), dayEnd(date),
            dayStart(date), dayEnd(date),
            dayStart(date), dayEnd(date),
            dayStart(date), dayEnd(date),
            dayStart(date), dayEnd(date)));

        result.put("healers", jdbc.query("""
            SELECT h.id, h.display_name AS name,
              (SELECT count(*) FROM auralife.case_episodes ce
                WHERE ce.healer_id = h.id AND ce.status = 'ACTIVE') AS active_cases,
              (SELECT count(DISTINCT ce.customer_id) FROM auralife.case_episodes ce
                WHERE ce.healer_id = h.id AND ce.status = 'ACTIVE') AS active_customers,
              (SELECT count(*) FROM auralife.appointments a
                WHERE a.healer_id = h.id AND a.scheduled_start_at >= ? AND a.scheduled_start_at < ?
                  AND a.status IN ('CONFIRMED', 'RESCHEDULED')) AS scheduled_sessions,
              (SELECT count(*) FROM auralife.therapy_sessions ts
                JOIN auralife.appointments a ON a.id = ts.appointment_id
                WHERE a.healer_id = h.id AND ts.status = 'COMPLETED'
                  AND ts.actual_end_at >= ? AND ts.actual_end_at < ?) AS completed_sessions,
              COALESCE(da.daily_capacity, 0) AS daily_capacity,
              GREATEST(COALESCE(da.daily_capacity, 0) - (
                SELECT count(*) FROM auralife.appointments a
                WHERE a.healer_id = h.id AND a.scheduled_start_at >= ? AND a.scheduled_start_at < ?
                  AND a.status IN ('CONFIRMED', 'RESCHEDULED')
              ), 0) AS remaining_capacity,
              CASE
                WHEN EXISTS (SELECT 1 FROM auralife.healer_availability_exceptions e
                  WHERE e.healer_id = h.id AND e.available = false
                    AND e.starts_at < ? AND e.ends_at > ?) THEN 'Unavailable'
                WHEN COALESCE(da.active, (
                  EXISTS (SELECT 1 FROM auralife.healer_availability ha
                    WHERE ha.healer_id = h.id AND ha.active = true
                      AND ha.weekday = EXTRACT(DOW FROM ?::date)::smallint
                      AND (ha.effective_from IS NULL OR ha.effective_from <= ?)
                      AND (ha.effective_to IS NULL OR ha.effective_to >= ?))
                  OR EXISTS (SELECT 1 FROM auralife.healer_availability_exceptions e
                    WHERE e.healer_id = h.id AND e.available = true
                      AND e.starts_at < ? AND e.ends_at > ?)
                )) = false THEN 'Not scheduled'
                WHEN COALESCE(da.daily_capacity, 0) > 0 AND
                  (SELECT count(*) FROM auralife.appointments a
                  WHERE a.healer_id = h.id AND a.scheduled_start_at >= ? AND a.scheduled_start_at < ?
                    AND a.status IN ('CONFIRMED', 'RESCHEDULED')) >= da.daily_capacity THEN 'At capacity'
                ELSE 'Available'
              END AS availability_status,
              EXISTS (SELECT 1 FROM auralife.appointments x
                JOIN auralife.appointments y ON x.healer_id = y.healer_id AND x.id < y.id
                  AND x.scheduled_start_at < y.scheduled_end_at
                  AND y.scheduled_start_at < x.scheduled_end_at
                WHERE x.healer_id = h.id
                  AND x.status IN ('CONFIRMED', 'RESCHEDULED')
                  AND y.status IN ('CONFIRMED', 'RESCHEDULED')
                  AND x.scheduled_start_at < ? AND x.scheduled_end_at > ?) AS has_conflict
            FROM auralife.healers h
            LEFT JOIN auralife.healer_daily_availability da
              ON da.healer_id = h.id AND da.available_date = ?
            WHERE h.active = true
            ORDER BY h.display_name
            """, (rs, row) -> Map.<String, Object>of(
                "id", rs.getObject("id").toString(),
                "name", rs.getString("name"),
                "activeCases", rs.getLong("active_cases"),
                "activeCustomers", rs.getLong("active_customers"),
                "scheduledSessions", rs.getLong("scheduled_sessions"),
                "completedSessions", rs.getLong("completed_sessions"),
                "dailyCapacity", rs.getLong("daily_capacity"),
                "remainingCapacity", rs.getLong("remaining_capacity"),
                "availabilityStatus", rs.getString("availability_status"),
                "schedulingConflict", rs.getBoolean("has_conflict")),
            dayStart(date), dayEnd(date),
            dayStart(date), dayEnd(date),
            dayStart(date), dayEnd(date),
            dayEnd(date), dayStart(date),
            date, date, date,
            dayEnd(date), dayStart(date),
            dayStart(date), dayEnd(date),
            dayEnd(date), dayStart(date), date));

        result.put("sessions", sessionsFor(dayStart(date), dayEnd(date)));
        result.put("upcomingSessions", sessionsFor(dayStart(date), dayStart(date.plusDays(7))));
        result.put("unassignedSessions", jdbc.query("""
            SELECT a.id, a.booking_reference, c.full_name AS customer_name, a.requested_start_at, a.status
            FROM auralife.appointments a
            JOIN auralife.customers c ON c.id = a.customer_id
            WHERE a.healer_id IS NULL AND a.status = 'PENDING'
              AND a.requested_start_at >= ? AND a.requested_start_at < ?
            ORDER BY a.requested_start_at LIMIT 100
            """, (rs, row) -> Map.<String, Object>of(
                "id", rs.getObject("id").toString(),
                "bookingReference", rs.getString("booking_reference"),
                "customerName", rs.getString("customer_name"),
                "requestedStartAt", rs.getObject("requested_start_at"),
                "status", rs.getString("status")),
            dayStart(date), dayEnd(date)));
        result.put("cases", jdbc.query("""
            SELECT ce.id, ce.case_ref, ce.title, ce.status, ce.start_date, c.id AS customer_id,
              c.full_name AS customer_name, c.phone_e164, h.display_name AS healer_name,
              GREATEST(
                COALESCE((SELECT max(p.session_count) FROM auralife.appointments a
                  JOIN auralife.programs p ON p.id = a.program_id
                  WHERE a.case_episode_id = ce.id), 0),
                (SELECT count(*) FROM auralife.appointments a WHERE a.case_episode_id = ce.id
                  AND a.status NOT IN ('CANCELLED', 'REJECTED'))
              ) AS planned_sessions,
              (SELECT count(*) FROM auralife.appointments a
                JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
                WHERE a.case_episode_id = ce.id AND ts.status = 'COMPLETED') AS completed_sessions,
              (SELECT max(ts.actual_end_at) FROM auralife.appointments a
                JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
                WHERE a.case_episode_id = ce.id AND ts.status = 'COMPLETED') AS last_session_at,
              (ce.healer_id IS NULL) AS unassigned,
              (
                ce.start_date < (now() AT TIME ZONE 'Asia/Kolkata')::date - 30
                AND
                NOT EXISTS (SELECT 1 FROM auralife.appointments a
                  JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
                  WHERE a.case_episode_id = ce.id AND ts.status = 'COMPLETED'
                    AND ts.actual_end_at >= now() - interval '30 days')
                AND NOT EXISTS (SELECT 1 FROM auralife.appointments a
                  WHERE a.case_episode_id = ce.id AND a.scheduled_start_at >= now()
                    AND a.status IN ('CONFIRMED', 'RESCHEDULED'))
              ) AS delayed
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id = ce.customer_id
            LEFT JOIN auralife.healers h ON h.id = ce.healer_id
            WHERE ce.status = 'ACTIVE'
              AND (? = '' OR c.full_name ILIKE ? OR c.phone_e164 ILIKE ? OR c.id::text ILIKE ?)
            ORDER BY (ce.healer_id IS NULL) DESC, ce.start_date ASC, c.full_name
            LIMIT 200
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id").toString());
                item.put("caseRef", rs.getString("case_ref"));
                item.put("title", rs.getString("title"));
                item.put("status", rs.getString("status"));
                item.put("startDate", rs.getObject("start_date"));
                item.put("customerId", rs.getObject("customer_id").toString());
                item.put("customerName", rs.getString("customer_name"));
                item.put("customerPhone", Objects.toString(rs.getObject("phone_e164"), ""));
                item.put("healerName", rs.getString("healer_name"));
                int plannedSessions = rs.getInt("planned_sessions");
                int completedSessions = rs.getInt("completed_sessions");
                int progressPercent = plannedSessions == 0 ? 0
                    : Math.min(100, completedSessions * 100 / plannedSessions);
                boolean unassigned = rs.getBoolean("unassigned");
                boolean delayed = rs.getBoolean("delayed");
                item.put("plannedSessions", plannedSessions);
                item.put("completedSessions", completedSessions);
                item.put("progressPercent", progressPercent);
                item.put("approachingCompletion", progressPercent >= 80 && progressPercent < 100);
                item.put("lastSessionAt", rs.getObject("last_session_at"));
                item.put("unassigned", unassigned);
                item.put("delayed", delayed);
                item.put("attentionReason", unassigned ? "Unassigned"
                    : delayed ? "No recent completed or upcoming session" : "");
                return item;
            }, term, like(term), like(term), like(term)));
        result.put("monthlyTrends", monthlyTrends(date));
        return result;
    }

    private java.util.List<Map<String, Object>> sessionsFor(
        java.time.OffsetDateTime start, java.time.OffsetDateTime end
    ) {
        return jdbc.query("""
            SELECT a.id, a.booking_reference, c.id AS customer_id, c.full_name AS customer_name,
              c.phone_e164, h.id AS healer_id, h.display_name AS healer_name, a.scheduled_start_at,
              a.status AS booking_status,
              CASE WHEN a.status = 'RESCHEDULED' THEN 'RESCHEDULED'
                ELSE COALESCE(ts.status, a.status, 'PENDING') END AS session_status
            FROM auralife.appointments a
            JOIN auralife.customers c ON c.id = a.customer_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
            WHERE a.scheduled_start_at >= ? AND a.scheduled_start_at < ?
              AND a.status NOT IN ('CANCELLED', 'REJECTED')
            ORDER BY a.scheduled_start_at, c.full_name
            """, (rs, row) -> Map.<String, Object>of(
                "id", rs.getObject("id").toString(),
                "healerId", Objects.toString(rs.getObject("healer_id"), ""),
                "customerId", rs.getObject("customer_id").toString(),
                "bookingReference", rs.getString("booking_reference"),
                "customerName", rs.getString("customer_name"),
                "customerPhone", Objects.toString(rs.getObject("phone_e164"), ""),
                "healerName", Objects.toString(rs.getString("healer_name"), "Unassigned"),
                "scheduledStartAt", rs.getObject("scheduled_start_at"),
                "bookingStatus", rs.getString("booking_status"),
                "sessionStatus", rs.getString("session_status")), start, end);
    }

    private java.util.List<Map<String, Object>> monthlyTrends(LocalDate referenceDate) {
        return jdbc.query("""
            WITH months AS (
              SELECT generate_series(
                date_trunc('month', ?::date)::date - interval '5 months',
                date_trunc('month', ?::date)::date,
                interval '1 month'
              )::date AS month_start
            )
            SELECT m.month_start,
              (SELECT count(*) FROM auralife.therapy_sessions ts
                WHERE ts.status = 'COMPLETED'
                  AND ts.actual_end_at >= (m.month_start::timestamp AT TIME ZONE 'Asia/Kolkata')
                  AND ts.actual_end_at < ((m.month_start + interval '1 month')::timestamp AT TIME ZONE 'Asia/Kolkata')
              ) AS completed_sessions,
              (SELECT count(*) FROM auralife.case_episodes ce
                WHERE ce.start_date >= m.month_start
                  AND ce.start_date < (m.month_start + interval '1 month')
              ) AS cases_started,
              (SELECT count(*) FROM auralife.case_episodes ce
                WHERE ce.completion_date >= m.month_start
                  AND ce.completion_date < (m.month_start + interval '1 month')
              ) AS cases_completed
            FROM months m ORDER BY m.month_start
            """, (rs, row) -> Map.<String, Object>of(
                "month", rs.getObject("month_start"),
                "completedSessions", rs.getLong("completed_sessions"),
                "casesStarted", rs.getLong("cases_started"),
                "casesCompleted", rs.getLong("cases_completed")),
            referenceDate, referenceDate);
    }

    private java.time.OffsetDateTime dayStart(LocalDate date) {
        return date.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
    }

    private java.time.OffsetDateTime dayEnd(LocalDate date) {
        return date.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
    }

    private String like(String term) {
        return "%" + term + "%";
    }
}
