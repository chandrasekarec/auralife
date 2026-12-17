package com.auralife.api.service;

import com.auralife.api.dto.AvailableDateResponse;
import com.auralife.api.dto.AvailableSlotResponse;
import com.auralife.api.dto.BookingSlotReservationResponse;
import com.auralife.api.dto.BookingSettingsRequest;
import com.auralife.api.dto.BookingSettingsResponse;
import com.auralife.api.dto.DailyAvailabilityRequest;
import com.auralife.api.dto.DailyAvailabilityResponse;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.entity.Healer;
import com.auralife.api.entity.SessionType;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.AppointmentRepository;
import com.auralife.api.repository.HealerRepository;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class BookingAvailabilityService {
    private static final List<AppointmentStatus> CONFIRMED_STATUSES =
        List.of(AppointmentStatus.CONFIRMED, AppointmentStatus.RESCHEDULED);

    private final JdbcTemplate jdbcTemplate;
    private final HealerRepository healerRepository;
    private final AppointmentRepository appointmentRepository;
    private final ObjectMapper objectMapper;
    private final HolidayManagementService holidayManagementService;

    public BookingAvailabilityService(
        JdbcTemplate jdbcTemplate,
        HealerRepository healerRepository,
        AppointmentRepository appointmentRepository,
        ObjectMapper objectMapper,
        HolidayManagementService holidayManagementService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.healerRepository = healerRepository;
        this.appointmentRepository = appointmentRepository;
        this.objectMapper = objectMapper;
        this.holidayManagementService = holidayManagementService;
    }

    @Transactional(readOnly = true)
    public BookingSettingsResponse settings(UUID healerId) {
        ensureActiveHealer(healerId);
        Integer frequency = jdbcTemplate.query("""
            SELECT monthly_booking_frequency
            FROM auralife.healer_booking_settings
            WHERE healer_id = ?
            """, (rs, row) -> rs.getInt("monthly_booking_frequency"), healerId)
            .stream().findFirst().orElse(7);
        return new BookingSettingsResponse(healerId, frequency);
    }

    @Transactional
    public BookingSettingsResponse updateSettings(UUID healerId, BookingSettingsRequest request) {
        ensureActiveHealer(healerId);
        jdbcTemplate.update("""
            INSERT INTO auralife.healer_booking_settings (healer_id, monthly_booking_frequency)
            VALUES (?, ?)
            ON CONFLICT (healer_id) DO UPDATE
            SET monthly_booking_frequency = EXCLUDED.monthly_booking_frequency,
                updated_at = now()
            """, healerId, request.monthlyBookingFrequency());
        return settings(healerId);
    }

    @Transactional(readOnly = true)
    public List<DailyAvailabilityResponse> availability(UUID healerId, LocalDate from, LocalDate to) {
        ensureActiveHealer(healerId);
        validateRange(from, to);
        return jdbcTemplate.query("""
            SELECT healer_id, available_date, daily_capacity,
                   CAST(time_slots AS VARCHAR) AS time_slots, active
            FROM auralife.healer_daily_availability
            WHERE healer_id = ? AND available_date >= ? AND available_date <= ?
            ORDER BY available_date
            """, (rs, row) -> new DailyAvailabilityResponse(
                rs.getObject("healer_id", UUID.class),
                rs.getObject("available_date", LocalDate.class),
                rs.getInt("daily_capacity"),
                Math.max(0, rs.getInt("daily_capacity") - confirmedForDate(
                    rs.getObject("healer_id", UUID.class),
                    rs.getObject("available_date", LocalDate.class)
                )),
                readSlots(rs.getString("time_slots")),
                rs.getBoolean("active")
            ), healerId, from, to);
    }

    @Transactional
    public DailyAvailabilityResponse upsertAvailability(
        UUID healerId,
        LocalDate date,
        DailyAvailabilityRequest request
    ) {
        ensureActiveHealer(healerId);
        validateFutureDate(date);
        List<String> slots = normalizeSlots(request.timeSlots());
        jdbcTemplate.update("""
            INSERT INTO auralife.healer_daily_availability
                (healer_id, available_date, daily_capacity, time_slots, active)
            VALUES (?, ?, ?, ?::jsonb, true)
            ON CONFLICT (healer_id, available_date) DO UPDATE
            SET daily_capacity = EXCLUDED.daily_capacity,
                time_slots = EXCLUDED.time_slots,
                active = true,
                updated_at = now()
            """, healerId, date, request.dailyCapacity(), writeSlots(slots));
        return availability(healerId, date, date).getFirst();
    }

    @Transactional
    public void deleteAvailability(UUID healerId, LocalDate date) {
        ensureActiveHealer(healerId);
        jdbcTemplate.update("""
            DELETE FROM auralife.healer_daily_availability
            WHERE healer_id = ? AND available_date = ?
            """, healerId, date);
    }

    @Transactional(readOnly = true)
    public List<AvailableDateResponse> publicAvailability(
        UUID healerId,
        LocalDate from,
        LocalDate to
    ) {
        return publicAvailability(healerId, from, to, 60);
    }

    @Transactional(readOnly = true)
    public List<AvailableDateResponse> publicAvailability(
        UUID healerId,
        LocalDate from,
        LocalDate to,
        int durationMinutes
    ) {
        validateRange(from, to);
        List<DailyAvailabilityResponse> rows = healerId == null
            ? allAvailability(from, to)
            : availability(healerId, from, to);
        List<AvailableDateResponse> response = new ArrayList<>();
        for (DailyAvailabilityResponse row : rows) {
            if (!row.active()) continue;
            int confirmed = confirmedForDate(row.healerId(), row.availableDate())
                + activeReservationCountForDate(row.healerId(), row.availableDate());
            int remaining = Math.max(0, row.dailyCapacity() - confirmed);
            if (remaining == 0) continue;
            List<AvailableSlotResponse> slots = row.timeSlots().stream()
                .filter(time -> isExactSlotAvailable(
                    row.healerId(),
                    row.availableDate().atTime(LocalTime.parse(time)),
                    durationMinutes
                ))
                .map(slot -> new AvailableSlotResponse(slot, remaining))
                .toList();
            if (slots.isEmpty()) continue;
            response.add(new AvailableDateResponse(
                row.healerId(),
                row.availableDate(),
                row.dailyCapacity(),
                remaining,
                slots
            ));
        }
        return response;
    }

    @Transactional(readOnly = true)
    public UUID resolveHealerForSlot(OffsetDateTime requestedStartAt) {
        return resolveHealerForSlot(requestedStartAt, 60);
    }

    @Transactional(readOnly = true)
    public UUID resolveHealerForSlot(OffsetDateTime requestedStartAt, int durationMinutes) {
        LocalDate date = requestedStartAt.atZoneSameInstant(IndiaTime.ZONE).toLocalDate();
        String time = requestedStartAt.atZoneSameInstant(IndiaTime.ZONE).toLocalTime().toString();
        for (DailyAvailabilityResponse row : allAvailability(date, date)) {
            if (!row.active() || !row.timeSlots().contains(time)) continue;
            int remaining = row.dailyCapacity() - confirmedForDate(row.healerId(), date);
            if (remaining > 0 && validateBookingSlot(
                row.healerId(), requestedStartAt, durationMinutes, null
            )) return row.healerId();
        }
        return null;
    }

    @Transactional(readOnly = true)
    public boolean validateBookingSlot(UUID healerId, OffsetDateTime requestedStartAt) {
        return validateBookingSlot(healerId, requestedStartAt, null);
    }

    @Transactional(readOnly = true)
    public boolean validateBookingSlot(
        UUID healerId,
        OffsetDateTime requestedStartAt,
        UUID excludedAppointmentId
    ) {
        return validateBookingSlot(healerId, requestedStartAt, 60, excludedAppointmentId);
    }

    @Transactional(readOnly = true)
    public boolean validateBookingSlot(
        UUID healerId,
        OffsetDateTime requestedStartAt,
        int durationMinutes,
        UUID excludedAppointmentId
    ) {
        LocalDate date = requestedStartAt.atZoneSameInstant(IndiaTime.ZONE).toLocalDate();
        String time = requestedStartAt.atZoneSameInstant(IndiaTime.ZONE).toLocalTime().toString();
        List<DailyAvailabilityResponse> rows = availability(healerId, date, date);
        if (rows.isEmpty()) return false;
        DailyAvailabilityResponse row = rows.getFirst();
        if (!row.active() || !row.timeSlots().contains(time)) return false;
        OffsetDateTime endAt = requestedStartAt.plusMinutes(durationMinutes);
        if (!withinWeeklyWorkingHours(healerId, requestedStartAt, endAt)) return false;
        if (holidayManagementService.isUnavailable(healerId, requestedStartAt, endAt)) return false;
        if (confirmedForDate(healerId, date, excludedAppointmentId)
            + activeReservationCountForDate(healerId, date) >= row.dailyCapacity()) {
            return false;
        }
        if (appointmentRepository.hasScheduleConflict(
            healerId,
            excludedAppointmentId,
            CONFIRMED_STATUSES,
            requestedStartAt,
            endAt
        )) {
            return false;
        }
        return !hasReservationConflict(healerId, requestedStartAt, endAt);
    }

    private boolean withinWeeklyWorkingHours(
        UUID healerId,
        OffsetDateTime requestedStartAt,
        OffsetDateTime requestedEndAt
    ) {
        LocalDate date = requestedStartAt.atZoneSameInstant(IndiaTime.ZONE).toLocalDate();
        int weekday = date.getDayOfWeek().getValue() % 7;
        List<LocalTime[]> windows = jdbcTemplate.query("""
            SELECT start_time,end_time
            FROM auralife.healer_availability
            WHERE healer_id=? AND weekday=? AND active=true
              AND (effective_from IS NULL OR effective_from<=?)
              AND (effective_to IS NULL OR effective_to>=?)
            """, (rs, row) -> new LocalTime[] {
            rs.getObject("start_time", LocalTime.class),
            rs.getObject("end_time", LocalTime.class)
        }, healerId, weekday, date, date);
        if (windows.isEmpty()) {
            Integer configured = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM auralife.healer_availability
                WHERE healer_id=? AND active=true
                  AND (effective_from IS NULL OR effective_from<=?)
                """, Integer.class, healerId, date);
            return configured == null || configured == 0;
        }
        LocalDate endDate = requestedEndAt.atZoneSameInstant(IndiaTime.ZONE).toLocalDate();
        if (!date.equals(endDate)) return false;
        LocalTime start = requestedStartAt.atZoneSameInstant(IndiaTime.ZONE).toLocalTime();
        LocalTime end = requestedEndAt.atZoneSameInstant(IndiaTime.ZONE).toLocalTime();
        return windows.stream().anyMatch(window ->
            !start.isBefore(window[0]) && !end.isAfter(window[1]));
    }

    @Transactional
    public BookingSlotReservationResponse reserveSlot(
        UUID healerId,
        OffsetDateTime requestedStartAt,
        int durationMinutes,
        SessionType sessionFormat
    ) {
        ensureActiveHealer(healerId);
        validateHealerFormat(healerId, sessionFormat);
        OffsetDateTime startAt = IndiaTime.normalize(requestedStartAt);
        OffsetDateTime endAt = startAt.plusMinutes(durationMinutes);
        lockSlot(healerId, startAt, durationMinutes);
        deleteExpiredReservations();
        if (!validateBookingSlot(healerId, startAt, durationMinutes, null)) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "SLOT_UNAVAILABLE",
                "The selected date and time are no longer available."
            );
        }
        UUID reservationId = UUID.randomUUID();
        UUID token = UUID.randomUUID();
        OffsetDateTime expiresAt = OffsetDateTime.now(IndiaTime.ZONE).plusMinutes(5);
        jdbcTemplate.update("""
            INSERT INTO auralife.appointment_slot_reservations
                (id, healer_id, requested_start_at, requested_end_at, reservation_token, expires_at)
            VALUES (?, ?, ?, ?, ?, ?)
            """, reservationId, healerId, startAt, endAt, token, expiresAt);
        return new BookingSlotReservationResponse(
            reservationId,
            healerId,
            startAt,
            endAt,
            expiresAt
        );
    }

    @Transactional
    public void cancelReservation(UUID reservationId) {
        jdbcTemplate.update("""
            DELETE FROM auralife.appointment_slot_reservations
            WHERE id = ? AND consumed_at IS NULL
            """, reservationId);
    }

    @Transactional
    public boolean consumeReservation(
        UUID reservationId,
        UUID healerId,
        OffsetDateTime requestedStartAt,
        int durationMinutes,
        UUID appointmentId
    ) {
        OffsetDateTime startAt = IndiaTime.normalize(requestedStartAt);
        OffsetDateTime endAt = startAt.plusMinutes(durationMinutes);
        lockSlot(healerId, startAt, durationMinutes);
        Integer updated = jdbcTemplate.update("""
            UPDATE auralife.appointment_slot_reservations
            SET consumed_at = now(), appointment_id = ?
            WHERE id = ? AND healer_id = ? AND requested_start_at = ?
              AND requested_end_at = ? AND consumed_at IS NULL
              AND expires_at > now()
            """, appointmentId, reservationId, healerId, startAt, endAt);
        return updated == 1;
    }

    @Transactional
    public void lockSlot(UUID healerId, OffsetDateTime requestedStartAt, int durationMinutes) {
        LocalDate date = IndiaTime.normalize(requestedStartAt).toLocalDate();
        String key = healerId + ":" + date;
        jdbcTemplate.execute(
            "SELECT pg_advisory_xact_lock(hashtext(?)::bigint)",
            (java.sql.PreparedStatement ps) -> {
                ps.setString(1, key);
                ps.execute();
                return null;
            }
        );
    }

    @Transactional(readOnly = true)
    public boolean hasAvailabilityForDate(LocalDate date) {
        Integer count = jdbcTemplate.queryForObject("""
            SELECT count(*)
            FROM auralife.healer_daily_availability
            WHERE active = true AND available_date = ?
            """, Integer.class, date);
        return count != null && count > 0;
    }

    @Transactional(readOnly = true)
    public int monthlyBookingFrequency(UUID healerId) {
        return settings(healerId).monthlyBookingFrequency();
    }

    private List<DailyAvailabilityResponse> allAvailability(LocalDate from, LocalDate to) {
        return jdbcTemplate.query("""
            SELECT healer_id, available_date, daily_capacity,
                   CAST(time_slots AS VARCHAR) AS time_slots, active
            FROM auralife.healer_daily_availability
            WHERE active = true AND available_date >= ? AND available_date <= ?
            ORDER BY available_date, healer_id
            """, (rs, row) -> new DailyAvailabilityResponse(
                rs.getObject("healer_id", UUID.class),
                rs.getObject("available_date", LocalDate.class),
                rs.getInt("daily_capacity"),
                Math.max(0, rs.getInt("daily_capacity") - confirmedForDate(
                    rs.getObject("healer_id", UUID.class),
                    rs.getObject("available_date", LocalDate.class)
                )),
                readSlots(rs.getString("time_slots")),
                rs.getBoolean("active")
            ), from, to);
    }

    private int confirmedForDate(UUID healerId, LocalDate date) {
        return confirmedForDate(healerId, date, null);
    }

    private int confirmedForDate(
        UUID healerId,
        LocalDate date,
        UUID excludedAppointmentId
    ) {
        OffsetDateTime start = date.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime end = start.plusDays(1);
        return (int) appointmentRepository.countConfirmedBookingsInPeriodExcluding(
            healerId,
            CONFIRMED_STATUSES,
            start,
            end,
            excludedAppointmentId
        );
    }

    private int activeReservationCountForDate(UUID healerId, LocalDate date) {
        OffsetDateTime start = date.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime end = start.plusDays(1);
        Integer count = jdbcTemplate.queryForObject("""
            SELECT count(*)
            FROM auralife.appointment_slot_reservations
            WHERE healer_id = ? AND consumed_at IS NULL
              AND expires_at > now()
              AND requested_start_at >= ? AND requested_start_at < ?
            """, Integer.class, healerId, start, end);
        return count == null ? 0 : count;
    }

    private boolean hasReservationConflict(
        UUID healerId,
        OffsetDateTime startAt,
        OffsetDateTime endAt
    ) {
        Integer count = jdbcTemplate.queryForObject("""
            SELECT count(*)
            FROM auralife.appointment_slot_reservations
            WHERE healer_id = ? AND consumed_at IS NULL
              AND expires_at > now()
              AND requested_start_at < ? AND requested_end_at > ?
            """, Integer.class, healerId, endAt, startAt);
        return count != null && count > 0;
    }

    private boolean isExactSlotAvailable(
        UUID healerId,
        LocalDate date,
        LocalTime time,
        int durationMinutes
    ) {
        OffsetDateTime startAt = date.atTime(time).atZone(IndiaTime.ZONE).toOffsetDateTime();
        return validateBookingSlot(healerId, startAt, durationMinutes, null);
    }

    private boolean isExactSlotAvailable(
        UUID healerId,
        java.time.LocalDateTime dateTime,
        int durationMinutes
    ) {
        return isExactSlotAvailable(
            healerId,
            dateTime.toLocalDate(),
            dateTime.toLocalTime(),
            durationMinutes
        );
    }

    private void deleteExpiredReservations() {
        jdbcTemplate.update("""
            DELETE FROM auralife.appointment_slot_reservations
            WHERE consumed_at IS NULL AND expires_at <= now()
            """);
    }

    @Transactional(readOnly = true)
    public void validateHealerFormat(UUID healerId, SessionType sessionFormat) {
        String configured = jdbcTemplate.query("""
            SELECT session_format FROM auralife.healers WHERE id = ?
            """, (rs, row) -> rs.getString("session_format"), healerId)
            .stream().findFirst().orElse(null);
        if (configured == null
            || (!"BOTH".equals(configured) && !sessionFormat.name().equals(configured))) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "HEALER_SESSION_FORMAT_UNAVAILABLE",
                "The selected healer does not support this session format."
            );
        }
    }

    private void ensureActiveHealer(UUID healerId) {
        Healer healer = healerRepository.findById(healerId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "HEALER_NOT_FOUND", "Healer was not found."));
        if (!healer.isActive()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ACTIVE_HEALER_NOT_FOUND", "Active healer was not found.");
        }
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to) || to.isAfter(from.plusDays(366))) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "INVALID_AVAILABILITY_RANGE",
                "Choose a date range of no more than 366 days."
            );
        }
    }

    private void validateFutureDate(LocalDate date) {
        if (date == null || date.isBefore(LocalDate.now(IndiaTime.ZONE))) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "INVALID_AVAILABILITY_DATE",
                "Availability dates must be today or in the future."
            );
        }
    }

    private List<String> normalizeSlots(List<String> slots) {
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String slot : slots) {
            try {
                normalized.add(LocalTime.parse(slot).toString());
            } catch (RuntimeException exception) {
                throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_TIME_SLOT",
                    "Time slots must use 24-hour HH:mm format."
                );
            }
        }
        if (normalized.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TIME_SLOTS", "At least one time slot is required.");
        }
        return normalized.stream().sorted().toList();
    }

    private String writeSlots(List<String> slots) {
        try {
            return objectMapper.writeValueAsString(slots);
        } catch (RuntimeException exception) {
            throw new IllegalStateException("Time slots could not be serialized.", exception);
        }
    }

    private List<String> readSlots(String json) {
        try {
            JsonNode node = objectMapper.readTree(json);
            List<String> slots = new ArrayList<>();
            node.forEach(value -> slots.add(value.asString()));
            return slots;
        } catch (RuntimeException exception) {
            throw new IllegalStateException("Stored time slots could not be read.", exception);
        }
    }
}
