package com.auralife.api.service;

import com.auralife.api.dto.HolidayConflictResponse;
import com.auralife.api.dto.HolidayDashboardResponse;
import com.auralife.api.dto.HolidayResponse;
import com.auralife.api.dto.HolidayUpsertRequest;
import com.auralife.api.dto.PublicHolidayResponse;
import com.auralife.api.exception.ApiException;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HolidayManagementService {
    private static final Set<String> HOLIDAY_TYPES = Set.of(
        "PRACTICE_HOLIDAY", "PUBLIC_HOLIDAY", "HEALER_LEAVE", "WEEKLY_OFF",
        "SPECIAL_HOLIDAY", "EMERGENCY_CLOSURE", "HALF_DAY_HOLIDAY"
    );
    private static final Set<String> SCOPES = Set.of("PRACTICE", "SELECTED_HEALERS");
    private final JdbcTemplate jdbcTemplate;

    public HolidayManagementService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public HolidayDashboardResponse dashboard() {
        LocalDate today = LocalDate.now(IndiaTime.ZONE);
        return jdbcTemplate.queryForObject("""
            SELECT count(*) FILTER (WHERE approval_status <> 'CANCELLED') AS total_holidays,
                   count(*) FILTER (WHERE approval_status = 'APPROVED'
                       AND COALESCE(end_date, start_date) >= ?) AS upcoming_holidays,
                   count(*) FILTER (WHERE scope = 'PRACTICE'
                       AND approval_status = 'APPROVED') AS practice_holidays,
                   count(*) FILTER (WHERE holiday_type = 'HEALER_LEAVE'
                       AND approval_status <> 'CANCELLED') AS healer_holidays,
                   count(*) FILTER (WHERE approval_status IN ('PENDING','PENDING_REVIEW')) AS pending_requests,
                   count(*) FILTER (WHERE holiday_type = 'HEALER_LEAVE'
                       AND approval_status = 'APPROVED') AS approved_leave_requests
            FROM auralife.holiday_records
            """, (rs, row) -> new HolidayDashboardResponse(
                rs.getLong("total_holidays"),
                rs.getLong("upcoming_holidays"),
                rs.getLong("practice_holidays"),
                rs.getLong("healer_holidays"),
                rs.getLong("pending_requests"),
                rs.getLong("approved_leave_requests")
            ), today);
    }

    @Transactional(readOnly = true)
    public List<HolidayResponse> list(
        LocalDate from,
        LocalDate to,
        String type,
        String status,
        UUID healerId,
        String search
    ) {
        if (from != null && to != null && to.isBefore(from)) {
            throw badRequest("INVALID_HOLIDAY_RANGE", "The end date must be on or after the start date.");
        }
        String cleanSearch = search == null || search.isBlank() ? null : "%" + search.trim().toLowerCase() + "%";
        List<HolidayRecord> records = jdbcTemplate.query("""
            SELECT r.id, r.holiday_name, r.holiday_type, r.scope, r.approval_status,
                   r.start_date, r.end_date, r.start_time, r.end_time, r.recurrence_weekday,
                   r.description, r.internal_remarks, r.notification_required,
                   r.created_by, creator.email AS created_by_name, r.created_at,
                   r.updated_by, updater.email AS updated_by_name, r.updated_at,
                   r.decided_by, r.decision_reason
            FROM auralife.holiday_records r
            JOIN auralife.users creator ON creator.id = r.created_by
            JOIN auralife.users updater ON updater.id = r.updated_by
            WHERE (?::date IS NULL OR r.start_date <= ?)
              AND (?::date IS NULL OR (r.holiday_type = 'WEEKLY_OFF' AND r.end_date IS NULL)
                   OR COALESCE(r.end_date, r.start_date) >= ?)
              AND (?::varchar IS NULL OR r.holiday_type = ?)
              AND (?::varchar IS NULL OR r.approval_status = ?)
              AND (?::uuid IS NULL OR r.scope = 'PRACTICE' OR EXISTS (
                  SELECT 1 FROM auralife.holiday_record_healers rh
                  WHERE rh.holiday_id = r.id AND rh.healer_id = ?
              ))
              AND (?::varchar IS NULL OR lower(r.holiday_name) LIKE ? OR EXISTS (
                  SELECT 1 FROM auralife.holiday_record_healers rh
                  JOIN auralife.healers h ON h.id = rh.healer_id
                  WHERE rh.holiday_id = r.id AND lower(h.display_name) LIKE ?
              ))
            ORDER BY r.start_date, r.created_at DESC
            """, recordMapper(),
            to, to, from, from, type, type, status, status,
            healerId, healerId, cleanSearch, cleanSearch, cleanSearch
        );
        return records.stream().map(record -> response(record, false)).toList();
    }

    @Transactional
    public HolidayResponse createAdminHoliday(HolidayUpsertRequest request, UUID actorId) {
        Set<UUID> healerIds = validate(request, null);
        lockHealers(request.scope(), healerIds);
        ensureNoDuplicate(request, healerIds, null);
        HolidayRecord record = insert(request, healerIds, actorId, "PENDING_REVIEW");
        List<HolidayConflictResponse> conflicts = conflicts(record);
        String status = conflicts.isEmpty() ? "APPROVED" : "PENDING_REVIEW";
        jdbcTemplate.update("""
            UPDATE auralife.holiday_records
            SET approval_status = ?, decided_by = ?, decided_at = CASE WHEN ? = 'APPROVED' THEN now() END,
                decision_reason = CASE WHEN ? = 'APPROVED' THEN 'Created by administrator' END
            WHERE id = ?
            """, status, status.equals("APPROVED") ? actorId : null, status, status, record.id);
        writeHistory(record.id, actorId, status.equals("APPROVED") ? "APPROVED" : "PENDING_REVIEW",
            conflicts.isEmpty() ? null : "Existing confirmed appointments require review.");
        return response(getRecord(record.id), true);
    }

    @Transactional
    public HolidayResponse requestHealerLeave(HolidayUpsertRequest request, UUID actorUserId) {
        if (!"HEALER_LEAVE".equals(normalize(request.type()))) {
            throw badRequest("INVALID_LEAVE_REQUEST", "This endpoint only accepts healer leave requests.");
        }
        if (request.description() == null || request.description().isBlank()) {
            throw badRequest("LEAVE_REASON_REQUIRED", "Provide a reason for the leave request.");
        }
        UUID ownerHealerId = jdbcTemplate.query("""
            SELECT id FROM auralife.healers WHERE user_id = ? AND active = true
            """, (rs, row) -> rs.getObject("id", UUID.class), actorUserId)
            .stream().findFirst().orElseThrow(() ->
                new ApiException(HttpStatus.FORBIDDEN, "HEALER_PROFILE_REQUIRED", "An active healer profile is required."));
        HolidayUpsertRequest ownLeave = new HolidayUpsertRequest(
            request.name(), "HEALER_LEAVE", "SELECTED_HEALERS", request.startDate(), request.endDate(),
            request.startTime(), request.endTime(), null, request.description(), request.internalRemarks(),
            request.notificationRequired(), List.of(ownerHealerId), null
        );
        Set<UUID> healerIds = validate(ownLeave, null);
        ensureNoDuplicate(ownLeave, healerIds, null);
        HolidayRecord record = insert(ownLeave, healerIds, actorUserId, "PENDING");
        writeHistory(record.id, actorUserId, "LEAVE_REQUESTED", ownLeave.description());
        return response(getRecord(record.id), false);
    }

    @Transactional(readOnly = true)
    public List<HolidayResponse> healerRecords(UUID actorUserId) {
        UUID healerId = jdbcTemplate.query("""
            SELECT id FROM auralife.healers WHERE user_id = ?
            """, (rs, row) -> rs.getObject("id", UUID.class), actorUserId)
            .stream().findFirst().orElseThrow(() ->
                new ApiException(HttpStatus.FORBIDDEN, "HEALER_PROFILE_REQUIRED", "A healer profile is required."));
        List<HolidayRecord> records = jdbcTemplate.query("""
            SELECT r.id, r.holiday_name, r.holiday_type, r.scope, r.approval_status,
                   r.start_date, r.end_date, r.start_time, r.end_time, r.recurrence_weekday,
                   r.description, NULL AS internal_remarks, r.notification_required,
                   r.created_by, creator.email AS created_by_name, r.created_at,
                   r.updated_by, updater.email AS updated_by_name, r.updated_at,
                   r.decided_by, r.decision_reason
            FROM auralife.holiday_records r
            JOIN auralife.users creator ON creator.id = r.created_by
            JOIN auralife.users updater ON updater.id = r.updated_by
            WHERE (r.scope = 'PRACTICE' OR EXISTS (
                  SELECT 1 FROM auralife.holiday_record_healers rh
                  WHERE rh.holiday_id = r.id AND rh.healer_id = ?
              ))
            ORDER BY r.start_date DESC, r.created_at DESC
            """, recordMapper(), healerId);
        return records.stream().map(record -> response(record, false)).toList();
    }

    @Transactional
    public HolidayResponse decide(UUID holidayId, String decision, String reason, UUID actorId) {
        String normalized = decision.trim().toUpperCase();
        if (!Set.of("APPROVED", "REJECTED").contains(normalized)) {
            throw badRequest("INVALID_HOLIDAY_DECISION", "Choose APPROVED or REJECTED.");
        }
        HolidayRecord record = getRecord(holidayId);
        if (!Set.of("PENDING", "PENDING_REVIEW").contains(record.status)) {
            throw conflict("HOLIDAY_NOT_PENDING", "Only pending holiday or leave requests can be decided.");
        }
        if ("APPROVED".equals(normalized)) {
            lockHealers(record.scope, assignedHealers(holidayId));
            List<HolidayConflictResponse> conflicts = conflicts(record);
            if (!conflicts.isEmpty()) {
                throw conflict("HOLIDAY_BOOKING_CONFLICTS",
                    "Reschedule or cancel the listed confirmed appointments before approving this closure.");
            }
        }
        jdbcTemplate.update("""
            UPDATE auralife.holiday_records
            SET approval_status = ?, decided_by = ?, decided_at = now(), decision_reason = ?,
                updated_by = ?, updated_at = now()
            WHERE id = ?
            """, normalized, actorId, reason.trim(), actorId, holidayId);
        writeHistory(holidayId, actorId, normalized, reason.trim());
        return response(getRecord(holidayId), true);
    }

    @Transactional
    public HolidayResponse update(UUID holidayId, HolidayUpsertRequest request, UUID actorId) {
        HolidayRecord current = getRecord(holidayId);
        if ("CANCELLED".equals(current.status) || "REJECTED".equals(current.status)) {
            throw conflict("HOLIDAY_NOT_EDITABLE", "Cancelled or rejected records cannot be edited.");
        }
        if (request.changeReason() == null || request.changeReason().isBlank()) {
            throw badRequest("CHANGE_REASON_REQUIRED", "Provide a reason for editing this holiday.");
        }
        Set<UUID> healerIds = validate(request, holidayId);
        lockHealers(request.scope(), healerIds);
        ensureNoDuplicate(request, healerIds, holidayId);
        jdbcTemplate.update("""
            UPDATE auralife.holiday_records
            SET holiday_name = ?, holiday_type = ?, scope = ?, approval_status = 'PENDING_REVIEW',
                start_date = ?, end_date = ?, start_time = ?, end_time = ?, recurrence_weekday = ?,
                description = ?, internal_remarks = ?, notification_required = ?,
                updated_by = ?, updated_at = now(), decided_by = NULL, decided_at = NULL,
                decision_reason = NULL
            WHERE id = ?
            """, request.name().trim(), normalize(request.type()), normalize(request.scope()), request.startDate(),
            normalize(request.type()).equals("WEEKLY_OFF") ? request.endDate() : safeEndDate(request),
            request.startTime(), request.endTime(), request.recurrenceWeekday(),
            clean(request.description()), clean(request.internalRemarks()), request.notificationRequired(),
            actorId, holidayId);
        jdbcTemplate.update("DELETE FROM auralife.holiday_record_healers WHERE holiday_id = ?", holidayId);
        insertHealers(holidayId, healerIds);
        List<HolidayConflictResponse> conflicts = conflicts(getRecord(holidayId));
        if (conflicts.isEmpty()) {
            jdbcTemplate.update("""
                UPDATE auralife.holiday_records
                SET approval_status = 'APPROVED', decided_by = ?, decided_at = now(),
                    decision_reason = 'Updated by administrator'
                WHERE id = ?
                """, actorId, holidayId);
        }
        writeHistory(holidayId, actorId, "UPDATED", request.changeReason().trim());
        return response(getRecord(holidayId), true);
    }

    @Transactional
    public void cancel(UUID holidayId, String reason, UUID actorId) {
        HolidayRecord record = getRecord(holidayId);
        if ("CANCELLED".equals(record.status)) {
            throw conflict("HOLIDAY_ALREADY_CANCELLED", "This holiday is already cancelled.");
        }
        jdbcTemplate.update("""
            UPDATE auralife.holiday_records
            SET approval_status = 'CANCELLED', updated_by = ?, updated_at = now(),
                decided_by = ?, decided_at = now(), decision_reason = ?
            WHERE id = ?
            """, actorId, actorId, reason.trim(), holidayId);
        writeHistory(holidayId, actorId, "CANCELLED", reason.trim());
    }

    @Transactional(readOnly = true)
    public List<HolidayConflictResponse> conflicts(UUID holidayId) {
        return conflicts(getRecord(holidayId));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> history(UUID holidayId) {
        getRecord(holidayId);
        return jdbcTemplate.query("""
            SELECT h.action, h.reason, h.snapshot, h.created_at, h.actor_user_id,
                   u.email AS actor_email
            FROM auralife.holiday_record_history h
            JOIN auralife.users u ON u.id = h.actor_user_id
            WHERE h.holiday_id = ?
            ORDER BY h.created_at DESC
            """, (rs, row) -> Map.<String, Object>of(
                "action", rs.getString("action"),
                "reason", rs.getString("reason") == null ? "" : rs.getString("reason"),
                "snapshot", rs.getObject("snapshot"),
                "createdAt", rs.getObject("created_at", OffsetDateTime.class),
                "actorUserId", rs.getObject("actor_user_id", UUID.class),
                "actorEmail", rs.getString("actor_email")
            ), holidayId);
    }

    @Transactional(readOnly = true)
    public List<PublicHolidayResponse> publicHolidays(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from) || to.isAfter(from.plusDays(366))) {
            throw badRequest("INVALID_HOLIDAY_RANGE", "Choose a valid date range no longer than one year.");
        }
        List<HolidayRecord> records = jdbcTemplate.query("""
            SELECT r.id, r.holiday_name, r.holiday_type, r.scope, r.approval_status,
                   r.start_date, r.end_date, r.start_time, r.end_time, r.recurrence_weekday,
                   r.description, NULL AS internal_remarks, r.notification_required,
                   r.created_by, creator.email AS created_by_name, r.created_at,
                   r.updated_by, updater.email AS updated_by_name, r.updated_at,
                   r.decided_by, r.decision_reason
            FROM auralife.holiday_records r
            JOIN auralife.users creator ON creator.id = r.created_by
            JOIN auralife.users updater ON updater.id = r.updated_by
            WHERE r.scope = 'PRACTICE' AND r.approval_status = 'APPROVED'
              AND r.start_date <= ? AND ((r.holiday_type = 'WEEKLY_OFF' AND r.end_date IS NULL)
                   OR COALESCE(r.end_date, r.start_date) >= ?)
            ORDER BY r.start_date
            """, recordMapper(), to, from);
        return records.stream().map(record -> new PublicHolidayResponse(
            record.name, record.type, record.startDate, record.endDate, record.startTime,
            record.endTime, record.weekday, record.description
        )).toList();
    }

    @Transactional(readOnly = true)
    public boolean isUnavailable(UUID healerId, OffsetDateTime startsAt, OffsetDateTime endsAt) {
        OffsetDateTime normalizedStart = IndiaTime.normalize(startsAt);
        OffsetDateTime normalizedEnd = IndiaTime.normalize(endsAt);
        if (!normalizedEnd.isAfter(normalizedStart)) return true;
        LocalDate from = normalizedStart.toLocalDate();
        LocalDate to = normalizedEnd.toLocalDate();
        List<HolidayRecord> records = jdbcTemplate.query("""
            SELECT r.id, r.holiday_name, r.holiday_type, r.scope, r.approval_status,
                   r.start_date, r.end_date, r.start_time, r.end_time, r.recurrence_weekday,
                   r.description, r.internal_remarks, r.notification_required,
                   r.created_by, creator.email AS created_by_name, r.created_at,
                   r.updated_by, updater.email AS updated_by_name, r.updated_at,
                   r.decided_by, r.decision_reason
            FROM auralife.holiday_records r
            JOIN auralife.users creator ON creator.id = r.created_by
            JOIN auralife.users updater ON updater.id = r.updated_by
            WHERE r.approval_status = 'APPROVED'
              AND r.start_date <= ? AND COALESCE(r.end_date, ?) >= ?
            """, recordMapper(), to, to, from);
        LocalDateTime bookingStart = normalizedStart.toLocalDateTime();
        LocalDateTime bookingEnd = normalizedEnd.toLocalDateTime();
        for (HolidayRecord record : records) {
            Set<UUID> targetHealers = assignedHealers(record.id);
            if ("SELECTED_HEALERS".equals(record.scope) && !targetHealers.contains(healerId)) continue;
            if (overlaps(record, bookingStart, bookingEnd)) return true;
        }
        return false;
    }

    private HolidayRecord insert(
        HolidayUpsertRequest request,
        Set<UUID> healerIds,
        UUID actorId,
        String initialStatus
    ) {
        LocalDate endDate = safeEndDate(request);
        UUID id = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.holiday_records (
                holiday_name, holiday_type, scope, approval_status, start_date, end_date,
                start_time, end_time, recurrence_weekday, description, internal_remarks,
                notification_required, created_by, updated_by
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            RETURNING id
            """, UUID.class, request.name().trim(), normalize(request.type()), normalize(request.scope()), initialStatus,
            request.startDate(), endDate, request.startTime(), request.endTime(),
            request.recurrenceWeekday(), clean(request.description()), clean(request.internalRemarks()),
            request.notificationRequired(), actorId, actorId);
        insertHealers(id, healerIds);
        writeHistory(id, actorId, "CREATED", request.description());
        return getRecord(id);
    }

    private Set<UUID> validate(HolidayUpsertRequest request, UUID excludeId) {
        String type = request.type() == null ? "" : request.type().trim().toUpperCase();
        String scope = request.scope() == null ? "" : request.scope().trim().toUpperCase();
        if (!HOLIDAY_TYPES.contains(type) || !SCOPES.contains(scope)) {
            throw badRequest("INVALID_HOLIDAY_TYPE_OR_SCOPE", "Choose a supported holiday type and scope.");
        }
        if (request.startDate() == null || (request.endDate() != null && request.endDate().isBefore(request.startDate()))) {
            throw badRequest("INVALID_HOLIDAY_RANGE", "The end date must be on or after the start date.");
        }
        if ((request.startTime() == null) != (request.endTime() == null)
            || (request.startTime() != null && !request.endTime().isAfter(request.startTime()))) {
            throw badRequest("INVALID_HOLIDAY_TIME", "Provide both times and choose an end time after the start.");
        }
        if ("HALF_DAY_HOLIDAY".equals(type) && request.startTime() == null) {
            throw badRequest("HALF_DAY_TIME_REQUIRED", "Half-day closures require start and end times.");
        }
        if ("WEEKLY_OFF".equals(type)) {
            if (request.recurrenceWeekday() == null || request.recurrenceWeekday() < 0 || request.recurrenceWeekday() > 6) {
                throw badRequest("WEEKLY_OFF_DAY_REQUIRED", "Choose a recurring weekday from Sunday (0) to Saturday (6).");
            }
        } else if (request.recurrenceWeekday() != null) {
            throw badRequest("RECURRENCE_NOT_SUPPORTED", "Only weekly offs can have a recurring weekday.");
        }
        if ("HEALER_LEAVE".equals(type) && !"SELECTED_HEALERS".equals(scope)) {
            throw badRequest("LEAVE_SCOPE_REQUIRED", "Healer leave must be scoped to a healer.");
        }
        Set<UUID> healerIds = new HashSet<>(request.healerIds() == null ? List.of() : request.healerIds());
        if ("PRACTICE".equals(scope) && !healerIds.isEmpty()) {
            throw badRequest("HEALER_SCOPE_MISMATCH", "Practice-wide holidays cannot include healer selections.");
        }
        if ("SELECTED_HEALERS".equals(scope) && healerIds.isEmpty()) {
            throw badRequest("HEALER_SCOPE_REQUIRED", "Select at least one healer for this holiday.");
        }
        if ("HEALER_LEAVE".equals(type) && healerIds.size() != 1) {
            throw badRequest("SINGLE_HEALER_REQUIRED", "A leave record must apply to one healer.");
        }
        if (!healerIds.isEmpty()) {
            String placeholders = String.join(",", java.util.Collections.nCopies(healerIds.size(), "?"));
            Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM auralife.healers WHERE active = true AND id IN (" + placeholders + ")",
                Integer.class,
                healerIds.toArray()
            );
            if (count == null || count != healerIds.size()) {
                throw badRequest("ACTIVE_HEALER_REQUIRED", "Every selected healer must have an active profile.");
            }
        }
        return healerIds;
    }

    private void ensureNoDuplicate(HolidayUpsertRequest request, Set<UUID> healerIds, UUID excludeId) {
        List<UUID> candidates = jdbcTemplate.query("""
            SELECT id FROM auralife.holiday_records
            WHERE approval_status <> 'CANCELLED'
              AND holiday_type = ? AND scope = ? AND start_date = ?
              AND end_date IS NOT DISTINCT FROM ?
              AND start_time IS NOT DISTINCT FROM ? AND end_time IS NOT DISTINCT FROM ?
              AND (? IS NULL OR id <> ?)
            """, (rs, row) -> rs.getObject("id", UUID.class), normalize(request.type()), normalize(request.scope()),
            request.startDate(), safeEndDate(request), request.startTime(), request.endTime(),
            excludeId, excludeId);
        Set<UUID> sortedTargets = new HashSet<>(healerIds);
        for (UUID candidate : candidates) {
            if (assignedHealers(candidate).equals(sortedTargets)) {
                throw conflict("DUPLICATE_HOLIDAY", "A holiday with the same scope and time period already exists.");
            }
        }
    }

    private void insertHealers(UUID holidayId, Set<UUID> healerIds) {
        for (UUID healerId : healerIds) {
            jdbcTemplate.update("""
                INSERT INTO auralife.holiday_record_healers (holiday_id, healer_id)
                VALUES (?, ?)
                """, holidayId, healerId);
        }
    }

    private void lockHealers(String scope, Set<UUID> healerIds) {
        if ("PRACTICE".equalsIgnoreCase(scope)) {
            jdbcTemplate.query("""
                SELECT id FROM auralife.healers WHERE active = true ORDER BY id FOR UPDATE
                """, (rs, row) -> rs.getObject("id", UUID.class));
            return;
        }
        if (healerIds.isEmpty()) return;
        String placeholders = String.join(",", java.util.Collections.nCopies(healerIds.size(), "?"));
        jdbcTemplate.query(
            "SELECT id FROM auralife.healers WHERE active = true AND id IN (" + placeholders + ") ORDER BY id FOR UPDATE",
            (rs, row) -> rs.getObject("id", UUID.class),
            healerIds.toArray()
        );
    }

    private List<HolidayConflictResponse> conflicts(HolidayRecord record) {
        LocalDateTime beginning = record.startDate.atStartOfDay();
        LocalDateTime limit = record.endDate == null
            ? null
            : record.endDate.plusDays(1).atStartOfDay();
        List<AppointmentConflict> appointments = jdbcTemplate.query("""
            SELECT a.id, c.full_name, a.booking_reference, a.status AS booking_status,
                   COALESCE(a.scheduled_start_at, a.requested_start_at) AS booking_start_at,
                   COALESCE(a.scheduled_end_at,
                     COALESCE(a.scheduled_start_at, a.requested_start_at)
                     + make_interval(mins => COALESCE(p.session_duration_minutes, 60))) AS booking_end_at,
                   a.healer_id, h.display_name
            FROM auralife.appointments a
            JOIN auralife.customers c ON c.id = a.customer_id
            JOIN auralife.programs p ON p.id = a.program_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            WHERE a.status IN ('PENDING','CONFIRMED','RESCHEDULED')
              AND (? IS NULL OR COALESCE(a.scheduled_start_at, a.requested_start_at) < ?)
              AND COALESCE(a.scheduled_end_at,
                COALESCE(a.scheduled_start_at, a.requested_start_at)
                + make_interval(mins => COALESCE(p.session_duration_minutes, 60))) > ?
            ORDER BY COALESCE(a.scheduled_start_at, a.requested_start_at), a.booking_reference
            """, appointmentConflictMapper(),
            limit == null ? null : limit.atZone(IndiaTime.ZONE).toOffsetDateTime(),
            limit == null ? null : limit.atZone(IndiaTime.ZONE).toOffsetDateTime(),
            beginning.atZone(IndiaTime.ZONE).toOffsetDateTime());
        Set<UUID> targetHealers = assignedHealers(record.id);
        return appointments.stream()
            .filter(appointment -> "PRACTICE".equals(record.scope)
                || targetHealers.contains(appointment.healerId))
            .filter(appointment -> overlaps(record,
                appointment.startsAt.toLocalDateTime(), appointment.endsAt.toLocalDateTime()))
            .map(appointment -> new HolidayConflictResponse(
                appointment.id, appointment.customerName, appointment.bookingReference,
                appointment.bookingStatus, appointment.startsAt, appointment.endsAt,
                appointment.healerId, appointment.healerName
            )).toList();
    }

    private boolean overlaps(HolidayRecord record, LocalDateTime bookingStart, LocalDateTime bookingEnd) {
        LocalDate first = bookingStart.toLocalDate().isBefore(record.startDate)
            ? record.startDate : bookingStart.toLocalDate();
        LocalDate lastBookingDay = bookingEnd.toLocalTime().equals(LocalTime.MIDNIGHT)
            ? bookingEnd.toLocalDate().minusDays(1) : bookingEnd.toLocalDate();
        LocalDate last = record.endDate == null || record.endDate.isAfter(lastBookingDay)
            ? lastBookingDay : record.endDate;
        for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
            if (day.isBefore(record.startDate)
                || (record.endDate != null && day.isAfter(record.endDate))
                || (record.weekday != null && day.getDayOfWeek().getValue() % 7 != record.weekday)) {
                continue;
            }
            LocalDateTime closureStart = day.atTime(record.startTime == null ? LocalTime.MIN : record.startTime);
            LocalDateTime closureEnd = record.startTime == null
                ? day.plusDays(1).atStartOfDay()
                : day.atTime(record.endTime);
            if (bookingStart.isBefore(closureEnd) && bookingEnd.isAfter(closureStart)) return true;
        }
        return false;
    }

    private HolidayResponse response(HolidayRecord record, boolean includeConflicts) {
        List<HolidayResponse.Healer> assigned = jdbcTemplate.query("""
            SELECT h.id, h.display_name
            FROM auralife.holiday_record_healers rh
            JOIN auralife.healers h ON h.id = rh.healer_id
            WHERE rh.holiday_id = ?
            ORDER BY h.display_name
            """, (rs, row) -> new HolidayResponse.Healer(
                rs.getObject("id", UUID.class), rs.getString("display_name")
            ), record.id);
        return new HolidayResponse(
            record.id, "HOL-" + record.id.toString().substring(0, 8).toUpperCase(),
            record.name, record.type, record.scope, record.status, record.startDate, record.endDate,
            record.startTime, record.endTime, record.weekday, record.description, record.internalRemarks,
            record.notificationRequired, assigned, record.createdBy, record.createdByName, record.createdAt,
            record.updatedBy, record.updatedByName, record.updatedAt, record.decidedBy,
            record.decisionReason, includeConflicts ? conflicts(record) : List.of()
        );
    }

    private HolidayRecord getRecord(UUID id) {
        return jdbcTemplate.query("""
            SELECT r.id, r.holiday_name, r.holiday_type, r.scope, r.approval_status,
                   r.start_date, r.end_date, r.start_time, r.end_time, r.recurrence_weekday,
                   r.description, r.internal_remarks, r.notification_required,
                   r.created_by, creator.email AS created_by_name, r.created_at,
                   r.updated_by, updater.email AS updated_by_name, r.updated_at,
                   r.decided_by, r.decision_reason
            FROM auralife.holiday_records r
            JOIN auralife.users creator ON creator.id = r.created_by
            JOIN auralife.users updater ON updater.id = r.updated_by
            WHERE r.id = ?
            """, recordMapper(), id).stream().findFirst().orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "HOLIDAY_NOT_FOUND", "Holiday record was not found."));
    }

    private Set<UUID> assignedHealers(UUID holidayId) {
        return new HashSet<>(jdbcTemplate.query("""
            SELECT healer_id FROM auralife.holiday_record_healers WHERE holiday_id = ?
            """, (rs, row) -> rs.getObject("healer_id", UUID.class), holidayId));
    }

    private void writeHistory(UUID holidayId, UUID actorId, String action, String reason) {
        jdbcTemplate.update("""
            INSERT INTO auralife.holiday_record_history (holiday_id, actor_user_id, action, reason, snapshot)
            SELECT id, ?, ?, ?, jsonb_build_object(
                'name', holiday_name, 'type', holiday_type, 'scope', scope,
                'status', approval_status, 'startDate', start_date, 'endDate', end_date,
                'startTime', start_time, 'endTime', end_time
            )
            FROM auralife.holiday_records WHERE id = ?
            """, actorId, action, clean(reason), holidayId);
    }

    private RowMapper<HolidayRecord> recordMapper() {
        return (rs, row) -> {
            Number weekday = (Number) rs.getObject("recurrence_weekday");
            return new HolidayRecord(
            rs.getObject("id", UUID.class), rs.getString("holiday_name"), rs.getString("holiday_type"),
            rs.getString("scope"), rs.getString("approval_status"),
            rs.getObject("start_date", LocalDate.class), rs.getObject("end_date", LocalDate.class),
            rs.getObject("start_time", LocalTime.class), rs.getObject("end_time", LocalTime.class),
            weekday == null ? null : weekday.intValue(), rs.getString("description"),
            rs.getString("internal_remarks"), rs.getBoolean("notification_required"),
            rs.getObject("created_by", UUID.class), rs.getString("created_by_name"),
            rs.getObject("created_at", OffsetDateTime.class),
            rs.getObject("updated_by", UUID.class), rs.getString("updated_by_name"),
            rs.getObject("updated_at", OffsetDateTime.class), rs.getObject("decided_by", UUID.class),
            rs.getString("decision_reason")
            );
        };
    }

    private RowMapper<AppointmentConflict> appointmentConflictMapper() {
        return (rs, row) -> new AppointmentConflict(
            rs.getObject("id", UUID.class), rs.getString("full_name"), rs.getString("booking_reference"),
            rs.getString("booking_status"),
            IndiaTime.normalize(rs.getObject("booking_start_at", OffsetDateTime.class)),
            IndiaTime.normalize(rs.getObject("booking_end_at", OffsetDateTime.class)),
            rs.getObject("healer_id", UUID.class), rs.getString("display_name")
        );
    }

    private LocalDate safeEndDate(HolidayUpsertRequest request) {
        return "WEEKLY_OFF".equalsIgnoreCase(request.type())
            ? request.endDate() : request.endDate() == null ? request.startDate() : request.endDate();
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase();
    }

    private ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    private ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    private record HolidayRecord(
        UUID id,
        String name,
        String type,
        String scope,
        String status,
        LocalDate startDate,
        LocalDate endDate,
        LocalTime startTime,
        LocalTime endTime,
        Integer weekday,
        String description,
        String internalRemarks,
        boolean notificationRequired,
        UUID createdBy,
        String createdByName,
        OffsetDateTime createdAt,
        UUID updatedBy,
        String updatedByName,
        OffsetDateTime updatedAt,
        UUID decidedBy,
        String decisionReason
    ) {
    }

    private record AppointmentConflict(
        UUID id,
        String customerName,
        String bookingReference,
        String bookingStatus,
        OffsetDateTime startsAt,
        OffsetDateTime endsAt,
        UUID healerId,
        String healerName
    ) {
    }
}
