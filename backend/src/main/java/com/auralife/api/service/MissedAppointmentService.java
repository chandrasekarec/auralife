package com.auralife.api.service;

import com.auralife.api.dto.AppointmentStatusUpdateRequest;
import com.auralife.api.dto.AttendanceRecordRequest;
import com.auralife.api.dto.MissedAppointmentDashboardResponse;
import com.auralife.api.entity.Appointment;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.AppointmentRepository;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class MissedAppointmentService {
    private final JdbcTemplate jdbcTemplate;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentService appointmentService;

    public MissedAppointmentService(
        JdbcTemplate jdbcTemplate,
        AppointmentRepository appointmentRepository,
        AppointmentService appointmentService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.appointmentRepository = appointmentRepository;
        this.appointmentService = appointmentService;
    }

    @Transactional(readOnly = true)
    public MissedAppointmentDashboardResponse dashboard(
        LocalDate from,
        LocalDate to,
        String search,
        String attendanceStatus,
        String bookingType,
        UUID healerId,
        UUID customerId,
        UUID caseId
    ) {
        validateRange(from, to);
        OffsetDateTime rangeStart = from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime rangeEnd = to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        String searchTerm = StringUtils.hasText(search) ? "%" + search.trim().toLowerCase() + "%" : null;

        MissedAppointmentDashboardResponse.Summary summary = jdbcTemplate.queryForObject("""
            WITH latest_attendance AS (
                SELECT DISTINCT ON (appointment_id) appointment_id, attendance_status
                FROM auralife.appointment_attendance_records
                WHERE appointment_start_at >= ? AND appointment_start_at < ?
                ORDER BY appointment_id, recorded_at DESC, id DESC
            )
            SELECT count(*) FILTER (WHERE attendance_status IN ('CUSTOMER_NO_SHOW', 'HEALER_UNAVAILABLE')) AS total_missed,
                   count(*) FILTER (WHERE attendance_status = 'CUSTOMER_NO_SHOW') AS customer_no_shows,
                   count(*) FILTER (WHERE attendance_status = 'HEALER_UNAVAILABLE') AS healer_no_shows,
                   (SELECT count(*) FROM auralife.appointment_reschedule_requests
                    WHERE requested_at >= ? AND requested_at < ?) AS reschedule_requests,
                   (SELECT count(*) FROM auralife.appointment_reschedule_requests
                    WHERE status = 'PENDING' AND requested_at >= ? AND requested_at < ?) AS pending_rescheduling,
                   (SELECT count(*) FROM auralife.appointments
                    WHERE status = 'RESCHEDULED' AND scheduled_start_at >= ? AND scheduled_start_at < ?) AS rescheduled_appointments,
                   (SELECT count(*) FROM auralife.appointments
                    WHERE status = 'CANCELLED' AND COALESCE(scheduled_start_at, requested_start_at) >= ?
                      AND COALESCE(scheduled_start_at, requested_start_at) < ?) AS cancelled_appointments
            FROM latest_attendance
            """, (rs, row) -> new MissedAppointmentDashboardResponse.Summary(
                rs.getLong("total_missed"),
                rs.getLong("customer_no_shows"),
                rs.getLong("healer_no_shows"),
                rs.getLong("reschedule_requests"),
                rs.getLong("pending_rescheduling"),
                rs.getLong("rescheduled_appointments"),
                rs.getLong("cancelled_appointments")
            ), rangeStart, rangeEnd,
            rangeStart, rangeEnd, rangeStart, rangeEnd,
            rangeStart, rangeEnd, rangeStart, rangeEnd);

        List<MissedAppointmentDashboardResponse.AttendanceRecord> records = jdbcTemplate.query("""
            WITH attendance_events AS (
                SELECT ar.id, a.id AS appointment_id, a.booking_reference, c.id AS customer_id,
                       c.full_name AS customer_name, ce.id AS case_id, ce.case_ref, ce.title AS case_name,
                       ar.appointment_start_at, ar.healer_id, h.display_name AS healer_name,
                       a.session_type, a.booking_type, a.status AS booking_status, ts.status AS session_status,
                       ar.attendance_status, ar.reason, ar.remarks, ar.reported_by, ar.recorded_at
                FROM auralife.appointment_attendance_records ar
                JOIN auralife.appointments a ON a.id = ar.appointment_id
                JOIN auralife.customers c ON c.id = a.customer_id
                LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
                LEFT JOIN auralife.healers h ON h.id = ar.healer_id
                LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
                WHERE ar.appointment_start_at >= ? AND ar.appointment_start_at < ?
                UNION ALL
                SELECT a.id, a.id, a.booking_reference, c.id, c.full_name, ce.id, ce.case_ref, ce.title,
                       a.scheduled_start_at, a.healer_id, h.display_name, a.session_type, a.booking_type,
                       a.status, ts.status, 'SCHEDULED', NULL, NULL, NULL, NULL
                FROM auralife.appointments a
                JOIN auralife.customers c ON c.id = a.customer_id
                LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
                LEFT JOIN auralife.healers h ON h.id = a.healer_id
                LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
                WHERE a.status IN ('CONFIRMED', 'RESCHEDULED')
                  AND a.scheduled_start_at < now()
                  AND a.scheduled_start_at >= ? AND a.scheduled_start_at < ?
                  AND NOT EXISTS (
                      SELECT 1 FROM auralife.appointment_attendance_records prior
                      WHERE prior.appointment_id = a.id
                        AND prior.appointment_start_at = a.scheduled_start_at
                  )
                UNION ALL
                SELECT a.id, a.id, a.booking_reference, c.id, c.full_name, ce.id, ce.case_ref, ce.title,
                       COALESCE(a.scheduled_start_at, a.requested_start_at), a.healer_id, h.display_name,
                       a.session_type, a.booking_type, a.status, ts.status,
                       CASE WHEN a.status = 'COMPLETED' THEN 'ATTENDED'
                            WHEN a.status = 'CANCELLED' THEN 'CANCELLED'
                            ELSE 'RESCHEDULED' END,
                       NULL, NULL, NULL, NULL
                FROM auralife.appointments a
                JOIN auralife.customers c ON c.id = a.customer_id
                LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
                LEFT JOIN auralife.healers h ON h.id = a.healer_id
                LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
                WHERE a.status IN ('COMPLETED', 'CANCELLED', 'RESCHEDULED')
                  AND COALESCE(a.scheduled_start_at, a.requested_start_at) >= ?
                  AND COALESCE(a.scheduled_start_at, a.requested_start_at) < ?
                  AND NOT EXISTS (
                      SELECT 1 FROM auralife.appointment_attendance_records prior
                      WHERE prior.appointment_id = a.id
                        AND prior.appointment_start_at = COALESCE(a.scheduled_start_at, a.requested_start_at)
                  )
            )
            SELECT * FROM attendance_events
            WHERE (CAST(? AS varchar) IS NULL OR attendance_status = ?)
              AND (CAST(? AS varchar) IS NULL OR booking_type = ?)
              AND (CAST(? AS uuid) IS NULL OR healer_id = ?)
              AND (CAST(? AS uuid) IS NULL OR customer_id = ?)
              AND (CAST(? AS uuid) IS NULL OR case_id = ?)
              AND (CAST(? AS text) IS NULL OR lower(customer_name) LIKE ? OR lower(customer_id::text) LIKE ?
                   OR lower(booking_reference) LIKE ?)
            ORDER BY appointment_start_at DESC, recorded_at DESC NULLS LAST
            """, (rs, row) -> toRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("appointment_id", UUID.class),
                rs.getString("booking_reference"),
                rs.getObject("customer_id", UUID.class),
                rs.getString("customer_name"),
                rs.getObject("case_id", UUID.class),
                rs.getString("case_ref"),
                rs.getString("case_name"),
                rs.getObject("appointment_start_at", OffsetDateTime.class),
                rs.getObject("healer_id", UUID.class),
                rs.getString("healer_name"),
                rs.getString("session_type"),
                rs.getString("booking_type"),
                rs.getString("booking_status"),
                rs.getString("session_status"),
                rs.getString("attendance_status"),
                rs.getString("reason"),
                rs.getString("remarks"),
                rs.getObject("reported_by", UUID.class),
                rs.getObject("recorded_at", OffsetDateTime.class)
            ), rangeStart, rangeEnd, rangeStart, rangeEnd, rangeStart, rangeEnd,
            nullable(attendanceStatus), nullable(attendanceStatus),
            nullable(bookingType), nullable(bookingType),
            healerId, healerId, customerId, customerId, caseId, caseId,
            searchTerm, searchTerm, searchTerm, searchTerm);

        MissedAppointmentDashboardResponse.Analytics analytics = jdbcTemplate.queryForObject("""
            WITH latest_attendance AS (
                SELECT DISTINCT ON (appointment_id) appointment_id, attendance_status,
                       appointment_start_at, healer_id
                FROM auralife.appointment_attendance_records
                WHERE appointment_start_at >= ? AND appointment_start_at < ?
                ORDER BY appointment_id, recorded_at DESC, id DESC
            )
            SELECT COALESCE(round(
                       100.0 * count(*) FILTER (WHERE attendance_status = 'CUSTOMER_NO_SHOW')
                       / NULLIF(count(*) FILTER (WHERE attendance_status IN
                           ('ATTENDED', 'CUSTOMER_NO_SHOW', 'HEALER_UNAVAILABLE',
                            'CUSTOMER_CANCELLED', 'HEALER_CANCELLED'))::numeric, 0), 1), 0)
                       AS customer_no_show_rate,
                   COALESCE(round(
                       100.0 * count(*) FILTER (WHERE attendance_status = 'HEALER_UNAVAILABLE')
                       / NULLIF(count(*) FILTER (WHERE attendance_status IN
                           ('ATTENDED', 'CUSTOMER_NO_SHOW', 'HEALER_UNAVAILABLE',
                            'CUSTOMER_CANCELLED', 'HEALER_CANCELLED'))::numeric, 0), 1), 0)
                       AS healer_unavailability_rate,
                   COALESCE(round(
                       100.0 * count(*) FILTER (WHERE attendance_status IN
                           ('CUSTOMER_CANCELLED', 'HEALER_CANCELLED'))
                       / NULLIF(count(*) FILTER (WHERE attendance_status IN
                           ('ATTENDED', 'CUSTOMER_NO_SHOW', 'HEALER_UNAVAILABLE',
                            'CUSTOMER_CANCELLED', 'HEALER_CANCELLED'))::numeric, 0), 1), 0)
                       AS cancellation_rate,
                   (SELECT COALESCE(round(
                       100.0 * count(DISTINCT a.id) FILTER (WHERE sch.appointment_id IS NOT NULL)
                       / NULLIF(count(DISTINCT a.id)::numeric, 0), 1), 0)
                    FROM auralife.appointments a
                    LEFT JOIN (
                        SELECT DISTINCT appointment_id
                        FROM auralife.appointment_schedule_change_history
                    ) sch ON sch.appointment_id = a.id
                    WHERE a.status <> 'PENDING'
                      AND COALESCE(a.scheduled_start_at, a.requested_start_at) >= ?
                      AND COALESCE(a.scheduled_start_at, a.requested_start_at) < ?)
                       AS rescheduling_rate,
                   (SELECT count(*)
                    FROM latest_attendance la
                    JOIN auralife.appointments a ON a.id = la.appointment_id
                    WHERE a.booking_type = 'FREE_TRIAL'
                      AND la.attendance_status IN ('CUSTOMER_NO_SHOW', 'HEALER_UNAVAILABLE'))
                       AS free_trial_missed_appointments
            FROM latest_attendance
            """, (rs, row) -> new MissedAppointmentDashboardResponse.Analytics(
                rs.getDouble("customer_no_show_rate"),
                rs.getDouble("healer_unavailability_rate"),
                rs.getDouble("rescheduling_rate"),
                rs.getDouble("cancellation_rate"),
                rs.getLong("free_trial_missed_appointments"),
                List.of(),
                List.of()
            ), rangeStart, rangeEnd, rangeStart, rangeEnd);

        List<MissedAppointmentDashboardResponse.MissedTrend> trends = jdbcTemplate.query("""
              WITH latest_attendance AS (
                  SELECT DISTINCT ON (appointment_id) appointment_id, attendance_status,
                         appointment_start_at
                  FROM auralife.appointment_attendance_records
                  WHERE appointment_start_at >= ? AND appointment_start_at < ?
                  ORDER BY appointment_id, recorded_at DESC, id DESC
              )
              SELECT to_char(date_trunc('month', appointment_start_at AT TIME ZONE 'Asia/Kolkata'), 'YYYY-MM')
                       AS month,
                     count(*) AS missed_appointments
              FROM latest_attendance
              WHERE attendance_status IN ('CUSTOMER_NO_SHOW', 'HEALER_UNAVAILABLE')
            GROUP BY date_trunc('month', appointment_start_at AT TIME ZONE 'Asia/Kolkata')
            ORDER BY month
              """, (rs, row) -> new MissedAppointmentDashboardResponse.MissedTrend(
                  rs.getString("month"), rs.getLong("missed_appointments")
              ), rangeStart, rangeEnd);

        List<MissedAppointmentDashboardResponse.HealerPerformance> healerPerformance =
            jdbcTemplate.query("""
                WITH latest_attendance AS (
                    SELECT DISTINCT ON (appointment_id) appointment_id, attendance_status, healer_id
                    FROM auralife.appointment_attendance_records
                    WHERE appointment_start_at >= ? AND appointment_start_at < ?
                    ORDER BY appointment_id, recorded_at DESC, id DESC
                )
                SELECT la.healer_id, h.display_name,
                       count(*) AS reconciled_appointments,
                       count(*) FILTER (WHERE la.attendance_status = 'ATTENDED') AS attended_appointments,
                       count(*) FILTER (WHERE la.attendance_status IN
                           ('CUSTOMER_NO_SHOW', 'HEALER_UNAVAILABLE')) AS missed_appointments,
                       count(*) FILTER (WHERE la.attendance_status IN
                           ('CUSTOMER_CANCELLED', 'HEALER_CANCELLED')) AS cancelled_appointments
                FROM latest_attendance la
                LEFT JOIN auralife.healers h ON h.id = la.healer_id
                GROUP BY la.healer_id, h.display_name
                ORDER BY missed_appointments DESC, reconciled_appointments DESC, h.display_name
                """, (rs, row) -> new MissedAppointmentDashboardResponse.HealerPerformance(
                    rs.getObject("healer_id", UUID.class),
                    rs.getString("display_name"),
                    rs.getLong("reconciled_appointments"),
                    rs.getLong("attended_appointments"),
                    rs.getLong("missed_appointments"),
                    rs.getLong("cancelled_appointments")
                ), rangeStart, rangeEnd);

        analytics = new MissedAppointmentDashboardResponse.Analytics(
            analytics.customerNoShowRate(),
            analytics.healerUnavailabilityRate(),
            analytics.reschedulingRate(),
            analytics.cancellationRate(),
            analytics.freeTrialMissedAppointments(),
            trends,
            healerPerformance
        );
        return new MissedAppointmentDashboardResponse(summary, records, analytics);
    }

    @Transactional
    public MissedAppointmentDashboardResponse.AttendanceRecord recordAttendance(
        UUID appointmentId,
        AttendanceRecordRequest request,
        UUID actorId
    ) {
        Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "APPOINTMENT_NOT_FOUND", "Appointment was not found."
            ));
        if (appointment.getScheduledStartAt() == null) {
            throw new ApiException(
                HttpStatus.CONFLICT, "APPOINTMENT_NOT_SCHEDULED",
                "Attendance can only be recorded for an appointment with a confirmed schedule."
            );
        }
        if ((request.status() == AttendanceRecordRequest.AttendanceStatus.CUSTOMER_NO_SHOW
            || request.status() == AttendanceRecordRequest.AttendanceStatus.HEALER_UNAVAILABLE)
            && appointment.getScheduledStartAt().isAfter(OffsetDateTime.now(IndiaTime.ZONE))) {
            throw new ApiException(
                HttpStatus.CONFLICT, "APPOINTMENT_NOT_YET_DUE",
                "A no-show can only be recorded after the scheduled appointment time."
            );
        }

        AppointmentStatus targetStatus = switch (request.status()) {
            case ATTENDED -> AppointmentStatus.COMPLETED;
            case CUSTOMER_NO_SHOW, HEALER_UNAVAILABLE -> AppointmentStatus.NO_SHOW;
            case CUSTOMER_CANCELLED, HEALER_CANCELLED -> AppointmentStatus.CANCELLED;
        };
        appointmentService.updateStatus(appointmentId, new AppointmentStatusUpdateRequest(
            targetStatus, null, null, request.reason().trim()
        ), actorId);

        UUID recordId = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.appointment_attendance_records (
                appointment_id, attendance_status, appointment_start_at, healer_id,
                reason, remarks, reported_by)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            RETURNING id
            """, UUID.class, appointmentId, request.status().name(),
            appointment.getScheduledStartAt(), appointment.getHealerId(),
            request.reason().trim(), trimToNull(request.remarks()), actorId);

        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (
                actor_user_id, action, resource_type, resource_id, metadata)
            VALUES (?, 'APPOINTMENT_ATTENDANCE_RECORDED', 'APPOINTMENT', ?,
                    jsonb_build_object('attendanceStatus', ?, 'reason', ?, 'remarks', ?))
            """, actorId, appointmentId, request.status().name(),
            request.reason().trim(), trimToNull(request.remarks()));

        return jdbcTemplate.queryForObject("""
            SELECT ar.id, a.id AS appointment_id, a.booking_reference, c.id AS customer_id,
                   c.full_name AS customer_name, ce.id AS case_id, ce.case_ref, ce.title AS case_name,
                   ar.appointment_start_at, ar.healer_id, h.display_name AS healer_name,
                   a.session_type, a.booking_type, a.status AS booking_status, ts.status AS session_status,
                   ar.attendance_status, ar.reason, ar.remarks, ar.reported_by, ar.recorded_at
            FROM auralife.appointment_attendance_records ar
            JOIN auralife.appointments a ON a.id = ar.appointment_id
            JOIN auralife.customers c ON c.id = a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
            LEFT JOIN auralife.healers h ON h.id = ar.healer_id
            LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
            WHERE ar.id = ?
            """, (rs, row) -> toRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("appointment_id", UUID.class),
                rs.getString("booking_reference"),
                rs.getObject("customer_id", UUID.class),
                rs.getString("customer_name"),
                rs.getObject("case_id", UUID.class),
                rs.getString("case_ref"),
                rs.getString("case_name"),
                rs.getObject("appointment_start_at", OffsetDateTime.class),
                rs.getObject("healer_id", UUID.class),
                rs.getString("healer_name"),
                rs.getString("session_type"),
                rs.getString("booking_type"),
                rs.getString("booking_status"),
                rs.getString("session_status"),
                rs.getString("attendance_status"),
                rs.getString("reason"),
                rs.getString("remarks"),
                rs.getObject("reported_by", UUID.class),
                rs.getObject("recorded_at", OffsetDateTime.class)
            ), recordId);
    }

    @Transactional
    public MissedAppointmentDashboardResponse.AttendanceRecord reportHealerNoShow(
        UUID appointmentId,
        AttendanceRecordRequest request,
        UUID healerUserId
    ) {
        if (request.status() != AttendanceRecordRequest.AttendanceStatus.CUSTOMER_NO_SHOW) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST, "INVALID_HEALER_ATTENDANCE_STATUS",
                "Healers may report a customer no-show only."
            );
        }
        UUID healerId = jdbcTemplate.query("""
            SELECT h.id FROM auralife.healers h
            WHERE h.user_id=? AND h.active=true
            """, (rs, row) -> rs.getObject("id", UUID.class), healerUserId)
            .stream().findFirst().orElseThrow(() -> new ApiException(
                HttpStatus.FORBIDDEN, "HEALER_PROFILE_NOT_FOUND",
                "No active healer profile is linked to this login."
            ));
        List<Map<String, Object>> assigned = jdbcTemplate.query("""
            SELECT a.status,
              EXISTS (
                SELECT 1 FROM auralife.therapy_sessions ts
                WHERE ts.appointment_id=a.id
                  AND ts.status IN ('IN_PROGRESS','COMPLETED','MISSED','CANCELLED')
              ) AS session_closed_or_started
            FROM auralife.appointments a
            WHERE a.id=? AND a.healer_id=?
              AND EXISTS (
                SELECT 1 FROM auralife.case_assignment_history cah
                WHERE cah.case_episode_id=a.case_episode_id
                  AND cah.healer_id=? AND cah.unassigned_at IS NULL
              )
            FOR UPDATE OF a
            """, (rs, row) -> Map.<String, Object>of(
                "status", rs.getString("status"),
                "sessionClosedOrStarted", rs.getBoolean("session_closed_or_started")
            ),
            appointmentId, healerId, healerId);
        if (assigned.isEmpty()) {
            throw new ApiException(
                HttpStatus.FORBIDDEN, "SESSION_NOT_ASSIGNED",
                "This scheduled appointment is not assigned to this healer."
            );
        }
        Map<String, Object> appointment = assigned.getFirst();
        if (!List.of("CONFIRMED", "RESCHEDULED").contains(appointment.get("status"))
            || Boolean.TRUE.equals(appointment.get("sessionClosedOrStarted"))) {
            throw new ApiException(
                HttpStatus.CONFLICT, "NO_SHOW_NOT_AVAILABLE",
                "A no-show can only be reported for a scheduled session that has not started."
            );
        }
        return recordAttendance(appointmentId, request, healerUserId);
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from) || to.isAfter(from.plusDays(366))) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE",
                "Choose a date range from one day up to 367 days."
            );
        }
    }

    private MissedAppointmentDashboardResponse.AttendanceRecord toRecord(
        UUID id,
        UUID appointmentId,
        String bookingReference,
        UUID customerId,
        String customerName,
        UUID caseId,
        String caseReference,
        String caseName,
        OffsetDateTime appointmentAt,
        UUID healerId,
        String healerName,
        String sessionFormat,
        String bookingType,
        String bookingStatus,
        String sessionStatus,
        String attendanceStatus,
        String reason,
        String remarks,
        UUID reportedBy,
        OffsetDateTime recordedAt
    ) {
        return new MissedAppointmentDashboardResponse.AttendanceRecord(
            id, appointmentId, bookingReference, customerId, customerName, caseId,
            caseReference, caseName, appointmentAt == null ? null : IndiaTime.normalize(appointmentAt), healerId, healerName,
            sessionFormat, bookingType, bookingStatus, sessionStatus, attendanceStatus,
            reason, remarks, reportedBy, recordedAt == null ? null : IndiaTime.normalize(recordedAt)
        );
    }

    private Object nullable(String value) {
        return StringUtils.hasText(value) ? value : null;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
