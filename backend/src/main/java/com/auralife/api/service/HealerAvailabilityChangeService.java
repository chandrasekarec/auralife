package com.auralife.api.service;

import com.auralife.api.dto.DailyAvailabilityRequest;
import com.auralife.api.dto.HealerAvailabilityChangeRequest;
import com.auralife.api.entity.Healer;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.HealerRepository;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HealerAvailabilityChangeService {
    private static final DateTimeFormatter SLOT_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final HealerRepository healers;
    private final BookingAvailabilityService availability;
    private final JdbcTemplate jdbc;
    private final AuditTrailService audit;

    public HealerAvailabilityChangeService(
        HealerRepository healers,
        BookingAvailabilityService availability,
        JdbcTemplate jdbc,
        AuditTrailService audit
    ) {
        this.healers = healers;
        this.availability = availability;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public Map<String, Object> createPayload(UUID userId, HealerAvailabilityChangeRequest request) {
        UUID healerId = resolveHealerId(userId).getId();
        String changeType = required(request.changeType(), "changeType").toUpperCase(Locale.ROOT);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("healerId", healerId.toString());
        payload.put("changeType", changeType);
        if ("DATE_SPECIFIC".equals(changeType)) {
            LocalDate date = parseDate(request.date(), "date");
            validateRequestDate(date);
            if (request.closeDate() == null) {
                throw bad("AVAILABILITY_FIELD_REQUIRED", "Specify whether this date should be closed.");
            }
            boolean closeDate = Boolean.TRUE.equals(request.closeDate());
            payload.put("date", date.toString());
            payload.put("closeDate", closeDate);
            if (!closeDate) {
                int capacity = request.dailyCapacity() == null ? 0 : request.dailyCapacity();
                if (capacity < 1 || capacity > 100) {
                    throw bad("INVALID_DAILY_CAPACITY", "Daily capacity must be between 1 and 100.");
                }
                payload.put("dailyCapacity", capacity);
                payload.put("timeSlots", normalizeSlots(request.timeSlots()));
            }
        } else if ("WEEKLY_SCHEDULE".equals(changeType)) {
            int weekday = request.weekday() == null ? -1 : request.weekday();
            if (weekday < 0 || weekday > 6) {
                throw bad("INVALID_WEEKDAY", "Choose a weekday from Sunday through Saturday.");
            }
            LocalDate effectiveFrom = parseDate(request.effectiveFrom(), "effectiveFrom");
            validateRequestDate(effectiveFrom);
            if (request.dayOff() == null) {
                throw bad("AVAILABILITY_FIELD_REQUIRED", "Specify whether this weekday should be off.");
            }
            boolean dayOff = Boolean.TRUE.equals(request.dayOff());
            payload.put("weekday", weekday);
            payload.put("effectiveFrom", effectiveFrom.toString());
            payload.put("dayOff", dayOff);
            if (!dayOff) {
                LocalTime start = parseTime(request.startTime(), "startTime");
                LocalTime end = parseTime(request.endTime(), "endTime");
                if (!end.isAfter(start)) {
                    throw bad("INVALID_WORKING_HOURS", "The end time must be after the start time.");
                }
                payload.put("startTime", start.toString());
                payload.put("endTime", end.toString());
            }
        } else {
            throw bad("INVALID_CHANGE_TYPE", "Choose a date-specific or weekly-schedule change.");
        }
        return payload;
    }

    public void validateSubmissionPayload(UUID userId, Map<String, Object> payload) {
        if (payload == null) {
            throw bad("AVAILABILITY_REQUEST_REQUIRED", "Availability change details are required.");
        }
        HealerAvailabilityChangeRequest request = new HealerAvailabilityChangeRequest(
            string(payload.get("changeType")),
            string(payload.get("date")),
            booleanValue(payload.get("closeDate")),
            integerValue(payload.get("dailyCapacity")),
            stringsOrNull(payload.get("timeSlots")),
            integerValue(payload.get("weekday")),
            string(payload.get("effectiveFrom")),
            booleanValue(payload.get("dayOff")),
            string(payload.get("startTime")),
            string(payload.get("endTime"))
        );
        Map<String, Object> validated = createPayload(userId, request);
        if (!validated.get("healerId").equals(string(payload.get("healerId")))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "AVAILABILITY_REQUEST_OWNER_MISMATCH",
                "The availability request must belong to the submitting healer.");
        }
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMine(UUID userId) {
        return jdbc.query("""
            SELECT s.id,s.record_id,s.status,s.submitted_at,s.updated_at,
                   s.payload->>'changeType' AS change_type,
                   s.payload->>'date' AS requested_date,
                   s.payload->>'effectiveFrom' AS effective_from,
                   s.payload->>'weekday' AS weekday,
                   s.payload->>'closeDate' AS close_date,
                   s.payload->>'dayOff' AS day_off,
                   s.payload->>'dailyCapacity' AS daily_capacity,
                   s.payload->>'startTime' AS start_time,
                   s.payload->>'endTime' AS end_time,
                   jsonb_array_length(s.payload->'timeSlots') AS slot_count
            FROM auralife.approval_submissions s
            WHERE s.submitted_by=? AND s.record_type='OTHER'
              AND s.action='HEALER_AVAILABILITY_CHANGE'
            ORDER BY s.submitted_at DESC NULLS LAST,s.created_at DESC
            LIMIT 100
            """, (rs, row) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", rs.getObject("id", UUID.class));
            item.put("recordId", rs.getObject("record_id", UUID.class));
            item.put("status", rs.getString("status"));
            item.put("submittedAt", rs.getObject("submitted_at", OffsetDateTime.class));
            item.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
            item.put("changeType", rs.getString("change_type"));
            item.put("date", rs.getString("requested_date"));
            item.put("effectiveFrom", rs.getString("effective_from"));
            item.put("weekday", rs.getString("weekday"));
            item.put("closeDate", rs.getString("close_date"));
            item.put("dayOff", rs.getString("day_off"));
            item.put("dailyCapacity", rs.getString("daily_capacity"));
            item.put("startTime", rs.getString("start_time"));
            item.put("endTime", rs.getString("end_time"));
            item.put("slotCount", rs.getObject("slot_count", Integer.class));
            return item;
        }, userId);
    }

    @Transactional
    public void applyApproved(Map<String, Object> payload, UUID submittedBy, UUID reviewerId) {
        Healer submittingHealer = resolveHealerId(submittedBy);
        UUID payloadHealerId = parseUuid(payload.get("healerId"), "healerId");
        if (!submittingHealer.getId().equals(payloadHealerId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "AVAILABILITY_REQUEST_OWNER_MISMATCH",
                "The availability request is not owned by its submitting healer.");
        }
        Healer healer = healers.findActiveByIdForUpdate(submittingHealer.getId())
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND", "No active healer profile is linked to this request."));
        String changeType = required(string(payload.get("changeType")), "changeType")
            .toUpperCase(Locale.ROOT);
        if ("DATE_SPECIFIC".equals(changeType)) {
            applyDateSpecific(healer.getId(), payload, reviewerId);
        } else if ("WEEKLY_SCHEDULE".equals(changeType)) {
            applyWeeklySchedule(healer, payload, reviewerId);
        } else {
            throw bad("INVALID_CHANGE_TYPE", "The approved request has an unsupported change type.");
        }
    }

    private void applyDateSpecific(UUID healerId, Map<String, Object> payload, UUID reviewerId) {
        LocalDate date = parseDate(string(payload.get("date")), "date");
        validateRequestDate(date);
        List<OffsetDateTime> bookedStarts = bookedStarts(healerId, date, date);
        List<OffsetDateTime> reservedStarts = reservedStarts(healerId, date, date);
        boolean closeDate = Boolean.TRUE.equals(payload.get("closeDate"));
        if (closeDate) {
            if (!bookedStarts.isEmpty() || !reservedStarts.isEmpty()) {
                throw conflict("AVAILABILITY_CHANGE_BOOKING_CONFLICT",
                    "This date has a booking or active reservation and cannot be closed.");
            }
            availability.deleteAvailability(healerId, date);
            auditApplied(reviewerId, healerId, Map.of("date", date, "changeType", "DATE_CLOSED"));
            return;
        }

        int capacity = number(payload.get("dailyCapacity"), "dailyCapacity");
        List<String> slots = normalizeSlots(strings(payload.get("timeSlots")));
        List<OffsetDateTime> occupied = new ArrayList<>(bookedStarts);
        occupied.addAll(reservedStarts);
        validateOccupiedStarts(occupied, slots, capacity);
        availability.upsertAvailability(healerId, date, new DailyAvailabilityRequest(capacity, slots));
        auditApplied(reviewerId, healerId, Map.of(
            "date", date,
            "dailyCapacity", capacity,
            "timeSlots", slots
        ));
    }

    private void applyWeeklySchedule(Healer healer, Map<String, Object> payload, UUID reviewerId) {
        int weekday = number(payload.get("weekday"), "weekday");
        if (weekday < 0 || weekday > 6) {
            throw bad("INVALID_WEEKDAY", "The approved request has an invalid weekday.");
        }
        LocalDate effectiveFrom = parseDate(string(payload.get("effectiveFrom")), "effectiveFrom");
        validateRequestDate(effectiveFrom);
        boolean dayOff = Boolean.TRUE.equals(payload.get("dayOff"));
        LocalTime start = null;
        LocalTime end = null;
        if (!dayOff) {
            start = parseTime(string(payload.get("startTime")), "startTime");
            end = parseTime(string(payload.get("endTime")), "endTime");
            if (!end.isAfter(start)) {
                throw bad("INVALID_WORKING_HOURS", "The end time must be after the start time.");
            }
        }
        validateWeeklyAppointments(healer.getId(), weekday, effectiveFrom, start, end, dayOff);

        List<Map<String, Object>> rows = jdbc.query("""
            SELECT id,effective_from
            FROM auralife.healer_availability
            WHERE healer_id=? AND weekday=? AND active=true
              AND (effective_to IS NULL OR effective_to>=?)
            FOR UPDATE
            """, (rs, row) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", rs.getObject("id", UUID.class));
            item.put("effectiveFrom", rs.getObject("effective_from", LocalDate.class));
            return item;
        }, healer.getId(), weekday, effectiveFrom);
        LocalDate previousDay = effectiveFrom.minusDays(1);
        for (Map<String, Object> row : rows) {
            LocalDate rowStart = (LocalDate) row.get("effectiveFrom");
            if (rowStart == null || rowStart.isBefore(effectiveFrom)) {
                jdbc.update("""
                    UPDATE auralife.healer_availability
                    SET effective_to=?,updated_at=now()
                    WHERE id=?
                    """, previousDay, row.get("id"));
            } else {
                jdbc.update("""
                    UPDATE auralife.healer_availability
                    SET active=false,updated_at=now()
                    WHERE id=?
                    """, row.get("id"));
            }
        }
        if (!dayOff) {
            String timezone = healer.getTimezone() == null || healer.getTimezone().isBlank()
                ? IndiaTime.ZONE_ID : healer.getTimezone();
            jdbc.update("""
                INSERT INTO auralife.healer_availability(
                    healer_id,weekday,start_time,end_time,timezone,effective_from,active)
                VALUES (?,?,?,?,?,?,true)
                """, healer.getId(), weekday, start, end, timezone, effectiveFrom);
        }
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("weekday", weekday);
        after.put("effectiveFrom", effectiveFrom);
        after.put("dayOff", dayOff);
        if (!dayOff) {
            after.put("startTime", start);
            after.put("endTime", end);
        }
        auditApplied(reviewerId, healer.getId(), after);
    }

    private void validateWeeklyAppointments(
        UUID healerId,
        int weekday,
        LocalDate effectiveFrom,
        LocalTime start,
        LocalTime end,
        boolean dayOff
    ) {
        List<OffsetDateTime[]> occupied = jdbc.query("""
            SELECT starts_at,ends_at FROM (
                SELECT COALESCE(a.scheduled_start_at,a.requested_start_at) AS starts_at,
                       COALESCE(a.scheduled_end_at,
                           COALESCE(a.scheduled_start_at,a.requested_start_at)
                               + COALESCE(p.session_duration_minutes,60) * interval '1 minute') AS ends_at
                FROM auralife.appointments a
                JOIN auralife.programs p ON p.id=a.program_id
                WHERE a.healer_id=? AND a.status IN ('PENDING','CONFIRMED','RESCHEDULED')
                  AND COALESCE(a.scheduled_start_at,a.requested_start_at)>now()
                  AND (COALESCE(a.scheduled_start_at,a.requested_start_at)
                       AT TIME ZONE 'Asia/Kolkata')::date>=?
                  AND extract(dow FROM COALESCE(a.scheduled_start_at,a.requested_start_at)
                       AT TIME ZONE 'Asia/Kolkata')=?
                UNION ALL
                SELECT r.requested_start_at AS starts_at,r.requested_end_at AS ends_at
                FROM auralife.appointment_slot_reservations r
                WHERE r.healer_id=? AND r.consumed_at IS NULL AND r.expires_at>now()
                  AND r.requested_start_at>now()
                  AND (r.requested_start_at AT TIME ZONE 'Asia/Kolkata')::date>=?
                  AND extract(dow FROM r.requested_start_at AT TIME ZONE 'Asia/Kolkata')=?
            ) occupied_times
            """, (rs, row) -> new OffsetDateTime[] {
            rs.getObject("starts_at", OffsetDateTime.class),
            rs.getObject("ends_at", OffsetDateTime.class)
        }, healerId, effectiveFrom, weekday, healerId, effectiveFrom, weekday);
        for (OffsetDateTime[] booking : occupied) {
            if (dayOff) {
                throw conflict("AVAILABILITY_CHANGE_BOOKING_CONFLICT",
                    "A scheduled booking or active reservation falls on this weekday after the requested effective date.");
            }
            LocalTime bookingStart = booking[0].atZoneSameInstant(IndiaTime.ZONE).toLocalTime();
            LocalTime bookingEnd = booking[1].atZoneSameInstant(IndiaTime.ZONE).toLocalTime();
            if (bookingStart.isBefore(start) || bookingEnd.isAfter(end)) {
                throw conflict("AVAILABILITY_CHANGE_BOOKING_CONFLICT",
                    "The proposed weekly hours do not cover a scheduled booking or active reservation.");
            }
        }
    }

    private List<OffsetDateTime> bookedStarts(UUID healerId, LocalDate from, LocalDate to) {
        OffsetDateTime start = from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime end = to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        return jdbc.query("""
            SELECT COALESCE(a.scheduled_start_at,a.requested_start_at) AS starts_at
            FROM auralife.appointments a
            WHERE a.healer_id=? AND a.status IN ('PENDING','CONFIRMED','RESCHEDULED')
              AND COALESCE(a.scheduled_start_at,a.requested_start_at)>now()
              AND COALESCE(a.scheduled_start_at,a.requested_start_at)>=?
              AND COALESCE(a.scheduled_start_at,a.requested_start_at)<?
            """, (rs, row) -> rs.getObject("starts_at", OffsetDateTime.class),
            healerId, start, end);
    }

    private List<OffsetDateTime> reservedStarts(UUID healerId, LocalDate from, LocalDate to) {
        OffsetDateTime start = from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime end = to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        return jdbc.query("""
            SELECT requested_start_at
            FROM auralife.appointment_slot_reservations
            WHERE healer_id=? AND consumed_at IS NULL AND expires_at>now()
              AND requested_start_at>now()
              AND requested_start_at>=? AND requested_start_at<?
            """, (rs, row) -> rs.getObject("requested_start_at", OffsetDateTime.class),
            healerId, start, end);
    }

    private void validateOccupiedStarts(List<OffsetDateTime> starts, List<String> slots, int capacity) {
        if (starts.size() > capacity) {
            throw conflict("AVAILABILITY_CHANGE_CAPACITY_CONFLICT",
                "Daily capacity cannot be lower than the number of existing bookings and active reservations.");
        }
        for (OffsetDateTime start : starts) {
            String localTime = start.atZoneSameInstant(IndiaTime.ZONE).toLocalTime().format(SLOT_FORMAT);
            if (!slots.contains(localTime)) {
                throw conflict("AVAILABILITY_CHANGE_BOOKING_CONFLICT",
                    "The proposed slots remove a time with an existing booking or active reservation.");
            }
        }
    }

    private void auditApplied(UUID reviewerId, UUID healerId, Map<String, Object> after) {
        audit.record(reviewerId, "HEALER_AVAILABILITY_CHANGE_APPLIED",
            "HEALER_AVAILABILITY", healerId, Map.of(), after,
            "Approved healer availability change request.", "SUCCESS", null, null, null);
    }

    private Healer resolveHealerId(UUID userId) {
        return healers.findByUserId(userId)
            .filter(healer -> healer != null && healer.isActive())
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND", "No active healer profile is linked to this login."));
    }

    private List<String> normalizeSlots(List<String> slots) {
        if (slots == null || slots.isEmpty() || slots.size() > 24) {
            throw bad("INVALID_TIME_SLOTS", "Provide between 1 and 24 appointment times.");
        }
        return slots.stream().map(slot -> parseTime(slot, "timeSlots").toString())
            .distinct().sorted().toList();
    }

    private List<String> strings(Object value) {
        if (!(value instanceof List<?> values)) {
            throw bad("INVALID_TIME_SLOTS", "The approved request has invalid appointment times.");
        }
        return values.stream().map(item -> {
            if (!(item instanceof String slot)) {
                throw bad("INVALID_TIME_SLOTS", "The approved request has invalid appointment times.");
            }
            return slot;
        }).toList();
    }

    private LocalDate parseDate(String value, String field) {
        try {
            return LocalDate.parse(required(value, field));
        } catch (DateTimeParseException exception) {
            throw bad("INVALID_AVAILABILITY_DATE", "Provide a valid " + field + " date.");
        }
    }

    private LocalTime parseTime(String value, String field) {
        if (value == null || !value.matches("([01]\\d|2[0-3]):[0-5]\\d")) {
            throw bad("INVALID_AVAILABILITY_TIME", "Provide a valid 24-hour " + field + " time.");
        }
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException exception) {
            throw bad("INVALID_AVAILABILITY_TIME", "Provide a valid 24-hour " + field + " time.");
        }
    }

    private void validateRequestDate(LocalDate date) {
        if (date.isBefore(LocalDate.now(IndiaTime.ZONE))) {
            throw bad("INVALID_AVAILABILITY_DATE", "Availability changes must be for today or a future date.");
        }
    }

    private UUID parseUuid(Object value, String field) {
        try {
            return UUID.fromString(required(string(value), field));
        } catch (IllegalArgumentException exception) {
            throw bad("INVALID_AVAILABILITY_REQUEST", "The approved request contains an invalid " + field + ".");
        }
    }

    private int number(Object value, String field) {
        if (value instanceof Number number) return number.intValue();
        throw bad("INVALID_AVAILABILITY_REQUEST", "The approved request contains an invalid " + field + ".");
    }

    private String string(Object value) {
        return value instanceof String text ? text : null;
    }

    private List<String> stringsOrNull(Object value) {
        if (value == null) return null;
        return strings(value);
    }

    private Integer integerValue(Object value) {
        return value instanceof Number number ? number.intValue() : null;
    }

    private Boolean booleanValue(Object value) {
        return value instanceof Boolean bool ? bool : null;
    }

    private String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw bad("AVAILABILITY_FIELD_REQUIRED", "Provide " + field + ".");
        }
        return value.trim();
    }

    private ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    private ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
