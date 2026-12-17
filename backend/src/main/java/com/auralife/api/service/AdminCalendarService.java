package com.auralife.api.service;

import com.auralife.api.dto.AdminCalendarBlockRequest;
import com.auralife.api.dto.AdminCalendarEvent;
import com.auralife.api.dto.AdminCalendarResponse;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.AppointmentRepository;
import com.auralife.api.repository.HealerRepository;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminCalendarService {
    private static final List<AppointmentStatus> SCHEDULED_STATUSES =
        List.of(AppointmentStatus.CONFIRMED, AppointmentStatus.RESCHEDULED);

    private final JdbcTemplate jdbcTemplate;
    private final AppointmentRepository appointmentRepository;
    private final HealerRepository healerRepository;
    private final AppointmentService appointmentService;

    public AdminCalendarService(
        JdbcTemplate jdbcTemplate,
        AppointmentRepository appointmentRepository,
        HealerRepository healerRepository,
        AppointmentService appointmentService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.appointmentRepository = appointmentRepository;
        this.healerRepository = healerRepository;
        this.appointmentService = appointmentService;
    }

    @Transactional(readOnly = true)
    public List<String> availableSlots(UUID appointmentId, UUID healerId, LocalDate date) {
        return appointmentService.availableScheduleSlots(appointmentId, healerId, date);
    }

    @Transactional(readOnly = true)
    public AdminCalendarResponse calendar(LocalDate from, LocalDate to) {
        validateRange(from, to);
        OffsetDateTime rangeStart = from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime rangeEnd = to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        List<AdminCalendarEvent> events = jdbcTemplate.query("""
            SELECT a.id, a.booking_reference, a.status AS booking_status,
                   ts.status AS session_status, a.booking_type, a.session_type,
                   c.full_name AS customer_name, c.id AS customer_id,
                   ce.id AS case_id, ce.case_ref AS case_reference, ce.title AS case_name,
                   p.slug AS program_name, a.requested_start_at, a.scheduled_start_at,
                   a.scheduled_end_at, COALESCE(ts.duration_minutes, p.session_duration_minutes) AS duration_minutes,
                   a.healer_id, h.display_name AS healer_name,
                   COALESCE(
                     (SELECT py.status FROM auralife.payments py
                      WHERE py.appointment_id = a.id ORDER BY py.created_at DESC LIMIT 1),
                     (SELECT i.status FROM auralife.invoices i
                      WHERE i.source_appointment_id = a.id ORDER BY i.created_at DESC LIMIT 1)
                   ) AS payment_status,
                   (SELECT hp.status FROM auralife.healing_plan_sessions hps
                    JOIN auralife.healing_plans hp ON hp.id = hps.plan_id
                    WHERE hps.appointment_id = a.id LIMIT 1) AS package_status
            FROM auralife.appointments a
            JOIN auralife.customers c ON c.id = a.customer_id
            JOIN auralife.programs p ON p.id = a.program_id
            LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
            WHERE COALESCE(a.scheduled_start_at, a.requested_start_at) >= ?
              AND COALESCE(a.scheduled_start_at, a.requested_start_at) < ?
            ORDER BY COALESCE(a.scheduled_start_at, a.requested_start_at), a.booking_reference
            """, (rs, row) -> new AdminCalendarEvent(
                rs.getObject("id", UUID.class),
                rs.getString("booking_reference"),
                rs.getString("booking_status"),
                rs.getString("session_status"),
                rs.getString("booking_type"),
                rs.getString("session_type"),
                rs.getString("customer_name"),
                rs.getObject("customer_id", UUID.class),
                rs.getObject("case_id", UUID.class),
                rs.getString("case_reference"),
                rs.getString("case_name"),
                rs.getString("program_name"),
                IndiaTime.normalize(rs.getObject("requested_start_at", OffsetDateTime.class)),
                rs.getObject("scheduled_start_at", OffsetDateTime.class) == null ? null
                    : IndiaTime.normalize(rs.getObject("scheduled_start_at", OffsetDateTime.class)),
                rs.getObject("scheduled_end_at", OffsetDateTime.class) == null ? null
                    : IndiaTime.normalize(rs.getObject("scheduled_end_at", OffsetDateTime.class)),
                rs.getObject("duration_minutes") instanceof Number duration ? duration.intValue() : null,
                rs.getObject("healer_id", UUID.class),
                rs.getString("healer_name"),
                rs.getString("payment_status"),
                rs.getString("package_status")
            ), rangeStart, rangeEnd);
        AdminCalendarResponse.CalendarStats stats = loadStats();
        List<AdminCalendarResponse.HealerWorkload> workload = loadTodayWorkload();
        List<AdminCalendarResponse.AvailabilityBlock> blocks = loadBlocks(rangeStart, rangeEnd);
        List<AdminCalendarResponse.HealerWorkingHour> weeklyAvailability = loadWorkingHours(from, to);
        List<AdminCalendarResponse.CalendarHoliday> holidays = loadHolidays(from, to);
        return new AdminCalendarResponse(events, stats, workload, blocks, weeklyAvailability, holidays);
    }

    @Transactional
    public AdminCalendarResponse.AvailabilityBlock createBlock(AdminCalendarBlockRequest request, UUID actorId) {
        var healer = healerRepository.findActiveByIdForUpdate(request.healerId())
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "ACTIVE_HEALER_NOT_FOUND", "Active healer was not found."
            ));
        OffsetDateTime startsAt = IndiaTime.normalize(request.startsAt());
        OffsetDateTime endsAt = IndiaTime.normalize(request.endsAt());
        if (!startsAt.isAfter(OffsetDateTime.now(IndiaTime.ZONE)) || !endsAt.isAfter(startsAt)) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST, "INVALID_BLOCK_TIME", "Choose a future time range with an end after its start."
            );
        }
        if (appointmentRepository.hasScheduleConflict(
            healer.getId(), null, SCHEDULED_STATUSES, startsAt, endsAt
        )) {
            throw new ApiException(
                HttpStatus.CONFLICT, "HEALER_SCHEDULE_CONFLICT",
                "The time block overlaps an existing appointment."
            );
        }
        AdminCalendarResponse.AvailabilityBlock block = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.healer_availability_exceptions
                (healer_id, starts_at, ends_at, available, note)
            VALUES (?, ?, ?, false, ?)
            RETURNING id, healer_id, starts_at, ends_at, note
            """, (rs, row) -> new AdminCalendarResponse.AvailabilityBlock(
                rs.getObject("id", UUID.class),
                rs.getObject("healer_id", UUID.class),
                healer.getDisplayName(),
                IndiaTime.normalize(rs.getObject("starts_at", OffsetDateTime.class)),
                IndiaTime.normalize(rs.getObject("ends_at", OffsetDateTime.class)),
                rs.getString("note")
            ), healer.getId(), startsAt, endsAt, request.reason().trim());
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (actor_user_id, action, resource_type, resource_id, metadata)
            VALUES (?, 'HEALER_AVAILABILITY_BLOCKED', 'HEALER_AVAILABILITY_EXCEPTION', ?,
              jsonb_build_object('healerId', ?, 'startsAt', ?, 'endsAt', ?, 'reason', ?))
            """, actorId, block.id(), healer.getId(), startsAt.toString(), endsAt.toString(), request.reason().trim());
        return block;
    }

    @Transactional
    public void deleteBlock(UUID blockId, UUID actorId) {
        AdminCalendarResponse.AvailabilityBlock block;
        try {
            block = jdbcTemplate.queryForObject("""
                SELECT e.id, e.healer_id, h.display_name, e.starts_at, e.ends_at, e.note
                FROM auralife.healer_availability_exceptions e
                JOIN auralife.healers h ON h.id = e.healer_id
                WHERE e.id = ? AND e.available = false
                """, (rs, row) -> new AdminCalendarResponse.AvailabilityBlock(
                    rs.getObject("id", UUID.class),
                    rs.getObject("healer_id", UUID.class),
                    rs.getString("display_name"),
                    IndiaTime.normalize(rs.getObject("starts_at", OffsetDateTime.class)),
                    IndiaTime.normalize(rs.getObject("ends_at", OffsetDateTime.class)),
                    rs.getString("note")
                ), blockId);
        } catch (EmptyResultDataAccessException exception) {
            throw new ApiException(HttpStatus.NOT_FOUND, "AVAILABILITY_BLOCK_NOT_FOUND", "Availability block was not found.");
        }
        int deleted = jdbcTemplate.update("""
            DELETE FROM auralife.healer_availability_exceptions
            WHERE id = ? AND available = false
            """, blockId);
        if (deleted == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "AVAILABILITY_BLOCK_NOT_FOUND", "Availability block was not found.");
        }
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (actor_user_id, action, resource_type, resource_id, metadata)
            VALUES (?, 'HEALER_AVAILABILITY_UNBLOCKED', 'HEALER_AVAILABILITY_EXCEPTION', ?,
              jsonb_build_object('healerId', ?, 'startsAt', ?, 'endsAt', ?, 'reason', ?))
            """, actorId, block.id(), block.healerId(), block.startsAt().toString(),
            block.endsAt().toString(), block.reason());
    }

    private AdminCalendarResponse.CalendarStats loadStats() {
        OffsetDateTime start = LocalDate.now(IndiaTime.ZONE).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime end = LocalDate.now(IndiaTime.ZONE).plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime now = OffsetDateTime.now(IndiaTime.ZONE);
        return jdbcTemplate.queryForObject("""
            SELECT count(*) FILTER (WHERE a.status IN ('CONFIRMED','RESCHEDULED','COMPLETED')
                       AND a.scheduled_start_at >= ? AND a.scheduled_start_at < ?) AS today_sessions,
                   count(*) FILTER (WHERE a.status IN ('CONFIRMED','RESCHEDULED')
                       AND a.scheduled_start_at >= ?) AS upcoming_sessions,
                   count(*) FILTER (WHERE a.status = 'PENDING') AS pending_confirmations,
                   count(*) FILTER (WHERE a.booking_type IN ('FREE_SAMPLE','THURSDAY_CAMP')
                       AND a.status NOT IN ('CANCELLED','REJECTED')) AS free_trial_sessions,
                   count(*) FILTER (WHERE ts.status = 'COMPLETED') AS completed_sessions,
                   count(*) FILTER (WHERE a.status = 'CANCELLED' OR ts.status = 'MISSED') AS cancelled_or_no_show
            FROM auralife.appointments a
            LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
            """, (rs, row) -> new AdminCalendarResponse.CalendarStats(
                rs.getLong("today_sessions"),
                rs.getLong("upcoming_sessions"),
                rs.getLong("pending_confirmations"),
                rs.getLong("free_trial_sessions"),
                rs.getLong("completed_sessions"),
                rs.getLong("cancelled_or_no_show")
            ), start, end, now);
    }

    private List<AdminCalendarResponse.HealerWorkload> loadTodayWorkload() {
        OffsetDateTime start = LocalDate.now(IndiaTime.ZONE).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime end = LocalDate.now(IndiaTime.ZONE).plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        return jdbcTemplate.query("""
            SELECT h.id AS healer_id, h.display_name,
                   count(a.id) AS sessions
            FROM auralife.healers h
            LEFT JOIN auralife.appointments a ON a.healer_id = h.id
              AND a.status IN ('CONFIRMED','RESCHEDULED')
              AND a.scheduled_start_at >= ? AND a.scheduled_start_at < ?
            WHERE h.active = true
            GROUP BY h.id, h.display_name
            ORDER BY sessions DESC, h.display_name
            """, (rs, row) -> new AdminCalendarResponse.HealerWorkload(
                rs.getObject("healer_id", UUID.class),
                rs.getString("display_name"),
                rs.getLong("sessions")
            ), start, end);
    }

    private List<AdminCalendarResponse.AvailabilityBlock> loadBlocks(
        OffsetDateTime from,
        OffsetDateTime to
    ) {
        return jdbcTemplate.query("""
            SELECT e.id, e.healer_id, h.display_name, e.starts_at, e.ends_at, e.note
            FROM auralife.healer_availability_exceptions e
            JOIN auralife.healers h ON h.id = e.healer_id
            WHERE e.available = false AND e.starts_at < ? AND e.ends_at > ?
            ORDER BY e.starts_at
            """, (rs, row) -> new AdminCalendarResponse.AvailabilityBlock(
                rs.getObject("id", UUID.class),
                rs.getObject("healer_id", UUID.class),
                rs.getString("display_name"),
                IndiaTime.normalize(rs.getObject("starts_at", OffsetDateTime.class)),
                IndiaTime.normalize(rs.getObject("ends_at", OffsetDateTime.class)),
                rs.getString("note")
            ), to, from);
    }

    private List<AdminCalendarResponse.HealerWorkingHour> loadWorkingHours(LocalDate from, LocalDate to) {
        return jdbcTemplate.query("""
            SELECT ha.healer_id, h.display_name, ha.weekday, ha.start_time, ha.end_time,
                   ha.effective_from, ha.effective_to
            FROM auralife.healer_availability ha
            JOIN auralife.healers h ON h.id = ha.healer_id
            WHERE ha.active = true AND h.active = true
              AND (ha.effective_from IS NULL OR ha.effective_from <= ?)
              AND (ha.effective_to IS NULL OR ha.effective_to >= ?)
            ORDER BY h.display_name, ha.weekday, ha.start_time
            """, (rs, row) -> new AdminCalendarResponse.HealerWorkingHour(
                rs.getObject("healer_id", UUID.class),
                rs.getString("display_name"),
                rs.getShort("weekday"),
                rs.getObject("start_time", java.time.LocalTime.class),
                rs.getObject("end_time", java.time.LocalTime.class),
                rs.getObject("effective_from", LocalDate.class),
                rs.getObject("effective_to", LocalDate.class)
            ), to, from);
    }

    private List<AdminCalendarResponse.CalendarHoliday> loadHolidays(LocalDate from, LocalDate to) {
        List<HolidayCalendarRecord> records = jdbcTemplate.query("""
            SELECT r.id, r.holiday_name, r.holiday_type, r.scope, r.start_date, r.end_date,
                   r.start_time, r.end_time, r.recurrence_weekday, r.description,
                   rh.healer_id, h.display_name AS healer_name
            FROM auralife.holiday_records r
            LEFT JOIN auralife.holiday_record_healers rh ON rh.holiday_id = r.id
            LEFT JOIN auralife.healers h ON h.id = rh.healer_id
            WHERE r.approval_status = 'APPROVED' AND r.start_date <= ?
              AND ((r.holiday_type = 'WEEKLY_OFF' AND r.end_date IS NULL)
                   OR COALESCE(r.end_date, r.start_date) >= ?)
            ORDER BY r.start_date, r.holiday_name, h.display_name
            """, (rs, row) -> {
                Number weekday = (Number) rs.getObject("recurrence_weekday");
                return new HolidayCalendarRecord(
                    rs.getObject("id", UUID.class),
                    rs.getString("holiday_name"),
                    rs.getString("holiday_type"),
                    rs.getString("scope"),
                    rs.getObject("start_date", LocalDate.class),
                    rs.getObject("end_date", LocalDate.class),
                    rs.getObject("start_time", java.time.LocalTime.class),
                    rs.getObject("end_time", java.time.LocalTime.class),
                    weekday == null ? null : weekday.intValue(),
                    rs.getString("description"),
                    rs.getObject("healer_id", UUID.class),
                    rs.getString("healer_name")
                );
            }, to, from);
        List<AdminCalendarResponse.CalendarHoliday> events = new java.util.ArrayList<>();
        for (HolidayCalendarRecord record : records) {
            LocalDate first = record.startDate().isBefore(from) ? from : record.startDate();
            LocalDate recordEnd = record.endDate() == null ? to : record.endDate();
            LocalDate last = recordEnd.isAfter(to) ? to : recordEnd;
            for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
                if (record.weekday() != null && day.getDayOfWeek().getValue() % 7 != record.weekday()) continue;
                events.add(new AdminCalendarResponse.CalendarHoliday(
                    day, record.description(), record.id(), record.name(), record.type(), record.scope(),
                    record.endDate(), record.startTime(), record.endTime(), record.healerId(), record.healerName()
                ));
            }
        }
        return events;
    }

    private record HolidayCalendarRecord(
        UUID id,
        String name,
        String type,
        String scope,
        LocalDate startDate,
        LocalDate endDate,
        java.time.LocalTime startTime,
        java.time.LocalTime endTime,
        Integer weekday,
        String description,
        UUID healerId,
        String healerName
    ) {
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from) || to.isAfter(from.plusDays(61))) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST, "INVALID_CALENDAR_RANGE",
                "Calendar range must be ordered and no longer than 62 days."
            );
        }
    }
}
