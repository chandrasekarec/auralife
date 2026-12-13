package com.auralife.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.auralife.api.dto.CampBookingRequest;
import com.auralife.api.dto.GuestAppointmentRequest;
import com.auralife.api.entity.Appointment;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.entity.BookingType;
import com.auralife.api.entity.Program;
import com.auralife.api.entity.SessionType;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.AppointmentRepository;
import com.auralife.api.repository.CustomerRepository;
import com.auralife.api.repository.ProgramRepository;
import com.auralife.api.service.AppointmentService;
import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class BookingRulesTests {
    @Autowired
    private AppointmentService appointmentService;

    @Autowired
    private ProgramRepository programRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private AppointmentRepository appointmentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void createAvailabilityTables() {
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.healer_daily_availability (
                healer_id uuid NOT NULL,
                available_date date NOT NULL,
                daily_capacity smallint NOT NULL,
                time_slots json NOT NULL,
                active boolean NOT NULL
            )
            """);
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.healer_booking_settings (
                healer_id uuid PRIMARY KEY,
                monthly_booking_frequency smallint NOT NULL DEFAULT 7
            )
            """);
        jdbcTemplate.execute("DELETE FROM auralife.healer_daily_availability");
        jdbcTemplate.execute("DELETE FROM auralife.healer_booking_settings");
    }

    @Test
    void oneFreeSamplePerCustomerAndLaterBookingsArePaid() {
        String slug = "booking-rules-" + UUID.randomUUID().toString().substring(0, 8);
        Program program = new Program(slug);
        program.setActive(true);
        program.setPublished(true);
        program.getSessionTypes().add(SessionType.ONLINE);
        program.setSessionDurationMinutes((short) 45);
        programRepository.saveAndFlush(program);

        String phone = "+1202555" + String.format(
            "%04d",
            Math.floorMod(UUID.randomUUID().hashCode(), 10_000)
        );
        GuestAppointmentRequest first = request(slug, "2099-01-10T10:00:00+05:30", null, phone);
        GuestAppointmentRequest second = request(slug, "2099-01-11T10:00:00+05:30", null, phone);

        var firstResult = appointmentService.requestGuestAppointment(first, UUID.randomUUID().toString());
        var secondResult = appointmentService.requestGuestAppointment(second, UUID.randomUUID().toString());

        assertEquals(BookingType.FREE_SAMPLE.name(), firstResult.bookingType());
        assertEquals(BookingType.PAID.name(), secondResult.bookingType());
        var customer = customerRepository.findByPhoneE164(phone).orElseThrow();
        assertNotNull(customer.getFreeSampleUsedAt());
        assertEquals(2, appointmentRepository.findAll().stream()
            .filter(appointment -> appointment.getCustomer().getId().equals(customer.getId()))
            .count());
    }

    @Test
    void confirmedBookingsConsumeDailyCapacity() {
        UUID healerId = insertActiveHealer();
        Program program = program("capacity-rules");
        GuestAppointmentRequest first = request(program.getSlug(), "2099-01-10T10:00:00+05:30");
        var firstResult = appointmentService.requestGuestAppointment(first, UUID.randomUUID().toString());

        Appointment appointment = appointmentRepository.findById(firstResult.appointmentId()).orElseThrow();
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointment.setHealerId(healerId);
        appointment.setScheduledStartAt(OffsetDateTime.parse("2099-01-10T10:00:00+05:30"));
        appointment.setScheduledEndAt(OffsetDateTime.parse("2099-01-10T10:45:00+05:30"));
        appointmentRepository.saveAndFlush(appointment);

        assertEquals(
            1,
            appointmentRepository.countConfirmedBookingsInPeriod(
                healerId,
                java.util.List.of(AppointmentStatus.CONFIRMED, AppointmentStatus.RESCHEDULED),
                OffsetDateTime.parse("2099-01-10T00:00:00+05:30"),
                OffsetDateTime.parse("2099-01-11T00:00:00+05:30")
            )
        );
    }

    @Test
    void campBookingsAreFreeAndDuplicateProtected() {
        Program program = programRepository.findBySlugAndActiveTrueAndPublishedTrue("free-sample")
            .orElseGet(() -> {
                Program campProgram = new Program("free-sample");
                campProgram.setActive(true);
                campProgram.setPublished(true);
                campProgram.getSessionTypes().add(SessionType.IN_PERSON);
                campProgram.setSessionDurationMinutes((short) 45);
                return programRepository.saveAndFlush(campProgram);
            });
        assertNotNull(program);

        LocalDate campDate = LocalDate.of(2099, 1, 1)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.THURSDAY));
        String phone = "+1202555" + String.format(
            "%04d",
            Math.floorMod(UUID.randomUUID().hashCode(), 10_000)
        );
        CampBookingRequest request = new CampBookingRequest(
            "Camp Customer",
            phone,
            null,
            null,
            null,
            campDate,
            true,
            true,
            false,
            false
        );

        var result = appointmentService.requestCampAppointment(
            request,
            UUID.randomUUID().toString(),
            null,
            LocalTime.of(10, 0)
        );
        assertEquals(BookingType.THURSDAY_CAMP.name(), result.bookingType());
        Appointment appointment = appointmentRepository.findById(result.appointmentId()).orElseThrow();
        assertEquals(campDate, appointment.getCampDate());
        assertEquals(
            1,
            appointmentRepository.countCampBookingsOnDate(
                campDate,
                java.util.List.of(AppointmentStatus.REJECTED, AppointmentStatus.CANCELLED)
            )
        );

        ApiException duplicate = assertThrows(ApiException.class, () ->
            appointmentService.requestCampAppointment(
                request,
                UUID.randomUUID().toString(),
                null,
                LocalTime.of(10, 0)
            )
        );
        assertEquals("CAMP_BOOKING_EXISTS", duplicate.getCode());
    }

    private GuestAppointmentRequest request(String slug, String requestedStartAt) {
        return request(slug, requestedStartAt, null,         "+12025550123");
    }

    private GuestAppointmentRequest request(
        String slug,
        String requestedStartAt,
        UUID healerId,
        String phone
    ) {
        return new GuestAppointmentRequest(
            "Booking Rules Test",
            phone,
            null,
            null,
            null,
            slug,
            OffsetDateTime.parse(requestedStartAt),
            "Asia/Kolkata",
            SessionType.ONLINE,
            true,
            true,
            null,
            null,
            healerId
        );
    }

    private Program program(String prefix) {
        String slug = prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
        Program program = new Program(slug);
        program.setActive(true);
        program.setPublished(true);
        program.getSessionTypes().add(SessionType.ONLINE);
        program.setSessionDurationMinutes((short) 45);
        return programRepository.saveAndFlush(program);
    }

    private UUID insertActiveHealer() {
        UUID userId = UUID.randomUUID();
        UUID healerId = UUID.randomUUID();
        jdbcTemplate.update("""
            INSERT INTO auralife.users
                (id, email, email_normalized, password_hash, status, created_at, updated_at)
            VALUES (?, ?, ?, ?, 'ACTIVE', now(), now())
            """, userId, "healer-" + userId + "@example.test", "healer-" + userId + "@example.test", "hash");
        jdbcTemplate.update("""
            INSERT INTO auralife.healers
                (id, user_id, display_name, timezone, active, created_at, updated_at)
            VALUES (?, ?, 'Test Healer', 'Asia/Kolkata', true, now(), now())
            """, healerId, userId);
        return healerId;
    }
}
