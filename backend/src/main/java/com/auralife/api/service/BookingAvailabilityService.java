package com.auralife.api.service;

import com.auralife.api.dto.AvailableDateResponse;
import com.auralife.api.dto.AvailableSlotResponse;
import com.auralife.api.dto.BookingSettingsRequest;
import com.auralife.api.dto.BookingSettingsResponse;
import com.auralife.api.dto.DailyAvailabilityRequest;
import com.auralife.api.dto.DailyAvailabilityResponse;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.entity.Healer;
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
import org.springframework.dao.DataAccessException;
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

    public BookingAvailabilityService(
        JdbcTemplate jdbcTemplate,
        HealerRepository healerRepository,
        AppointmentRepository appointmentRepository,
        ObjectMapper objectMapper
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.healerRepository = healerRepository;
        this.appointmentRepository = appointmentRepository;
        this.objectMapper = objectMapper;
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
        validateRange(from, to);
        List<DailyAvailabilityResponse> rows = healerId == null
            ? allAvailability(from, to)
            : availability(healerId, from, to);
        List<AvailableDateResponse> response = new ArrayList<>();
        for (DailyAvailabilityResponse row : rows) {
            if (!row.active()) continue;
            if (isHoliday(row.availableDate())) continue;
            int confirmed = confirmedForDate(row.healerId(), row.availableDate());
            int remaining = Math.max(0, row.dailyCapacity() - confirmed);
            if (remaining == 0) continue;
            response.add(new AvailableDateResponse(
                row.healerId(),
                row.availableDate(),
                row.dailyCapacity(),
                remaining,
                row.timeSlots().stream()
                    .map(slot -> new AvailableSlotResponse(slot, remaining))
                    .toList()
            ));
        }
        return response;
    }

    @Transactional(readOnly = true)
    public UUID resolveHealerForSlot(OffsetDateTime requestedStartAt) {
        LocalDate date = requestedStartAt.atZoneSameInstant(IndiaTime.ZONE).toLocalDate();
        String time = requestedStartAt.atZoneSameInstant(IndiaTime.ZONE).toLocalTime().toString();
        for (DailyAvailabilityResponse row : allAvailability(date, date)) {
            if (!row.active() || !row.timeSlots().contains(time)) continue;
            if (isHoliday(date)) continue;
            int remaining = row.dailyCapacity() - confirmedForDate(row.healerId(), date);
            if (remaining > 0) return row.healerId();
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
        LocalDate date = requestedStartAt.atZoneSameInstant(IndiaTime.ZONE).toLocalDate();
        if (isHoliday(date)) return false;
        String time = requestedStartAt.atZoneSameInstant(IndiaTime.ZONE).toLocalTime().toString();
        List<DailyAvailabilityResponse> rows = availability(healerId, date, date);
        if (rows.isEmpty()) return false;
        DailyAvailabilityResponse row = rows.getFirst();
        if (!row.active() || !row.timeSlots().contains(time)) return false;
        return confirmedForDate(healerId, date, excludedAppointmentId) < row.dailyCapacity();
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

    private boolean isHoliday(LocalDate date) {
        try {
            Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM auralife.holiday_dates WHERE holiday_date = ?",
                Integer.class,
                date
            );
            return count != null && count > 0;
        } catch (DataAccessException exception) {
            return false;
        }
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
