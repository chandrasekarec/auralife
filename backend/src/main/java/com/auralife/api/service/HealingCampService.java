package com.auralife.api.service;

import com.auralife.api.dto.CampBookingRequest;
import com.auralife.api.dto.CampDateAvailability;
import com.auralife.api.dto.HealingCampSettingsRequest;
import com.auralife.api.dto.HealingCampSettingsResponse;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.AppointmentRepository;
import com.auralife.api.time.IndiaTime;
import java.math.BigDecimal;
import java.net.URI;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HealingCampService {
    private static final DateTimeFormatter TIME_FORMATTER =
        DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    private final JdbcTemplate jdbcTemplate;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentService appointmentService;

    public HealingCampService(
        JdbcTemplate jdbcTemplate,
        AppointmentRepository appointmentRepository,
        AppointmentService appointmentService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.appointmentRepository = appointmentRepository;
        this.appointmentService = appointmentService;
    }

    @Transactional(readOnly = true)
    public HealingCampSettingsResponse publicSettings() {
        CampSettings settings = settings();
        return toResponse(settings);
    }

    @Transactional(readOnly = true)
    public HealingCampSettingsResponse adminSettings() {
        return toResponse(settings());
    }

    @Transactional
    public HealingCampSettingsResponse updateSettings(
        HealingCampSettingsRequest request,
        UUID actorId
    ) {
        validateSettings(request);
        int updated = jdbcTemplate.update("""
            UPDATE auralife.thursday_healing_camp_settings
            SET enabled = ?, booking_available = ?, start_time = ?::time,
                end_time = ?::time, address = ?, maps_destination_url = ?,
                latitude = ?, longitude = ?, max_participants = ?, updated_at = now()
            WHERE id = 1
            """,
            request.enabled(),
            request.bookingAvailable(),
            request.startTime(),
            request.endTime(),
            request.address().trim(),
            request.mapsDestinationUrl().trim(),
            request.latitude(),
            request.longitude(),
            request.maxParticipants()
        );
        if (updated == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "HEALING_CAMP_SETTINGS_NOT_FOUND",
                "Thursday Healing Camp settings were not found.");
        }
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (actor_user_id, action, resource_type, resource_id)
            VALUES (?, 'HEALING_CAMP_SETTINGS_UPDATED', 'HEALING_CAMP_SETTINGS', NULL)
            """, actorId);
        return toResponse(settings());
    }

    @Transactional
    public com.auralife.api.dto.AppointmentConfirmationResponse book(
        CampBookingRequest request,
        String idempotencyKey,
        UUID userId
    ) {
        CampSettings settings = settingsForUpdate();
        if (!settings.enabled()) {
            throw new ApiException(HttpStatus.CONFLICT, "HEALING_CAMP_DISABLED",
                "The Thursday Free Healing Camp is currently disabled.");
        }
        if (!settings.bookingAvailable()) {
            throw new ApiException(HttpStatus.CONFLICT, "HEALING_CAMP_BOOKING_CLOSED",
                "Booking is currently closed for the Thursday Free Healing Camp.");
        }
        if (request.campDate().getDayOfWeek() != DayOfWeek.THURSDAY) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CAMP_DATE",
                "Camp bookings must be for a Thursday.");
        }
        List<LocalDate> upcomingDates = upcomingThursdayDates(settings.startTime());
        if (!upcomingDates.contains(request.campDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CAMP_DATE_UNAVAILABLE",
                "Select one of the upcoming Thursday camp dates.");
        }

        long booked = appointmentRepository.countCampBookingsOnDate(
            request.campDate(),
            List.of(AppointmentStatus.REJECTED, AppointmentStatus.CANCELLED)
        );
        if (booked >= settings.maxParticipants()) {
            throw new ApiException(HttpStatus.CONFLICT, "HEALING_CAMP_FULL",
                "The selected Thursday Free Healing Camp is full.");
        }

        try {
            return appointmentService.requestCampAppointment(
                request,
                idempotencyKey,
                userId,
                settings.startTime()
            );
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "CAMP_BOOKING_EXISTS",
                "A free Thursday Healing Camp booking already exists for this customer and camp date.");
        }
    }

    private HealingCampSettingsResponse toResponse(CampSettings settings) {
        List<LocalDate> dates = settings.enabled() && settings.bookingAvailable()
            ? upcomingThursdayDates(settings.startTime())
            : List.of();
        List<CampDateAvailability> availability = dates.stream()
            .map(date -> {
                long count = appointmentRepository.countCampBookingsOnDate(
                    date,
                    List.of(AppointmentStatus.REJECTED, AppointmentStatus.CANCELLED)
                );
                int remaining = settings.bookingAvailable()
                    ? Math.max(settings.maxParticipants() - (int) count, 0)
                    : 0;
                return new CampDateAvailability(date, remaining);
            })
            .toList();
        return new HealingCampSettingsResponse(
            settings.enabled(),
            settings.bookingAvailable(),
            settings.startTime().toString(),
            settings.endTime().toString(),
            settings.startTime().format(TIME_FORMATTER) + " – " + settings.endTime().format(TIME_FORMATTER),
            settings.address(),
            settings.mapsDestinationUrl(),
            settings.latitude(),
            settings.longitude(),
            settings.maxParticipants(),
            availability
        );
    }

    private CampSettings settings() {
        return jdbcTemplate.queryForObject("""
            SELECT enabled, booking_available, start_time, end_time, address,
                   maps_destination_url, latitude, longitude, max_participants
            FROM auralife.thursday_healing_camp_settings
            WHERE id = 1
            """, (rs, row) -> new CampSettings(
            rs.getBoolean("enabled"),
            rs.getBoolean("booking_available"),
            rs.getTime("start_time").toLocalTime(),
            rs.getTime("end_time").toLocalTime(),
            rs.getString("address"),
            rs.getString("maps_destination_url"),
            rs.getBigDecimal("latitude"),
            rs.getBigDecimal("longitude"),
            rs.getInt("max_participants")
        ));
    }

    private CampSettings settingsForUpdate() {
        return jdbcTemplate.queryForObject("""
            SELECT enabled, booking_available, start_time, end_time, address,
                   maps_destination_url, latitude, longitude, max_participants
            FROM auralife.thursday_healing_camp_settings
            WHERE id = 1
            FOR UPDATE
            """, (rs, row) -> new CampSettings(
            rs.getBoolean("enabled"),
            rs.getBoolean("booking_available"),
            rs.getTime("start_time").toLocalTime(),
            rs.getTime("end_time").toLocalTime(),
            rs.getString("address"),
            rs.getString("maps_destination_url"),
            rs.getBigDecimal("latitude"),
            rs.getBigDecimal("longitude"),
            rs.getInt("max_participants")
        ));
    }

    private List<LocalDate> upcomingThursdayDates(LocalTime startTime) {
        OffsetDateTime now = OffsetDateTime.now(IndiaTime.ZONE);
        LocalDate date = now.toLocalDate();
        if (date.getDayOfWeek() != DayOfWeek.THURSDAY
            || now.toLocalTime().compareTo(startTime) >= 0) {
            date = date.plusDays(1);
            while (date.getDayOfWeek() != DayOfWeek.THURSDAY) {
                date = date.plusDays(1);
            }
        }
        List<LocalDate> dates = new ArrayList<>();
        for (int index = 0; index < 4; index++) {
            dates.add(date);
            date = date.plusWeeks(1);
        }
        return dates;
    }

    private void validateSettings(HealingCampSettingsRequest request) {
        LocalTime start = LocalTime.parse(request.startTime());
        LocalTime end = LocalTime.parse(request.endTime());
        if (!end.isAfter(start)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CAMP_TIMINGS",
                "Camp end time must be later than camp start time.");
        }
        if (request.latitude().compareTo(new BigDecimal("-90")) < 0
            || request.latitude().compareTo(new BigDecimal("90")) > 0
            || request.longitude().compareTo(new BigDecimal("-180")) < 0
            || request.longitude().compareTo(new BigDecimal("180")) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CAMP_COORDINATES",
                "Camp latitude and longitude are outside valid ranges.");
        }
        URI destination;
        try {
            destination = URI.create(request.mapsDestinationUrl().trim());
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_MAPS_DESTINATION",
                "Google Maps destination must be a valid URL.");
        }
        if (!"http".equals(destination.getScheme()) && !"https".equals(destination.getScheme())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_MAPS_DESTINATION",
                "Google Maps destination must use HTTP or HTTPS.");
        }
    }

    private record CampSettings(
        boolean enabled,
        boolean bookingAvailable,
        LocalTime startTime,
        LocalTime endTime,
        String address,
        String mapsDestinationUrl,
        BigDecimal latitude,
        BigDecimal longitude,
        int maxParticipants
    ) {
    }
}
