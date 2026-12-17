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
import com.auralife.api.service.BookingAvailabilityService;
import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.DayOfWeek;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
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
    private BookingAvailabilityService bookingAvailabilityService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void createAvailabilityTables() {
        PricingTestSchema.create(jdbcTemplate);
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.notification_automation_executions (
                id uuid DEFAULT random_uuid() PRIMARY KEY,
                rule_id uuid,
                external_execution_id varchar(120) NOT NULL UNIQUE,
                trigger_event varchar(80) NOT NULL,
                customer_id uuid,
                case_episode_id uuid,
                appointment_id uuid,
                session_id uuid,
                entity_type varchar(80),
                entity_id uuid,
                started_at timestamp with time zone NOT NULL DEFAULT now(),
                completed_at timestamp with time zone,
                duration_ms bigint,
                status varchar(24) NOT NULL DEFAULT 'PENDING',
                result varchar(40),
                error_details text,
                eligibility_result varchar(40),
                consent_result varchar(40),
                notification_ids jsonb NOT NULL DEFAULT '[]'::jsonb,
                created_at timestamp with time zone NOT NULL DEFAULT now(),
                updated_at timestamp with time zone NOT NULL DEFAULT now()
            )
            """);
        jdbcTemplate.execute("ALTER TABLE auralife.notification_deliveries ADD COLUMN IF NOT EXISTS customer_id uuid");
        jdbcTemplate.execute("ALTER TABLE auralife.notification_deliveries ADD COLUMN IF NOT EXISTS session_id uuid");
        jdbcTemplate.execute("ALTER TABLE auralife.notification_deliveries ADD COLUMN IF NOT EXISTS category varchar(40)");
        jdbcTemplate.execute("ALTER TABLE auralife.notification_deliveries ADD COLUMN IF NOT EXISTS source varchar(40)");
        jdbcTemplate.execute("ALTER TABLE auralife.notification_deliveries ADD COLUMN IF NOT EXISTS template_code varchar(80)");
        jdbcTemplate.execute("ALTER TABLE auralife.notification_deliveries ADD COLUMN IF NOT EXISTS scheduled_at timestamp with time zone");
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
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.holiday_records (
                id uuid PRIMARY KEY,
                holiday_name varchar(160) NOT NULL,
                holiday_type varchar(32) NOT NULL,
                scope varchar(24) NOT NULL,
                approval_status varchar(24) NOT NULL,
                start_date date NOT NULL,
                end_date date,
                start_time time,
                end_time time,
                recurrence_weekday smallint,
                description text,
                internal_remarks text,
                notification_required boolean NOT NULL,
                created_by uuid NOT NULL,
                created_at timestamp with time zone NOT NULL,
                updated_by uuid NOT NULL,
                updated_at timestamp with time zone NOT NULL,
                decided_by uuid,
                decision_reason text
            )
            """);
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.holiday_record_healers (
                holiday_id uuid NOT NULL,
                healer_id uuid NOT NULL,
                PRIMARY KEY (holiday_id, healer_id)
            )
            """);
        jdbcTemplate.execute("DELETE FROM auralife.holiday_record_healers");
        jdbcTemplate.execute("DELETE FROM auralife.holiday_records");
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.audit_logs (
                id uuid,
                actor_user_id uuid,
                action varchar(100) NOT NULL,
                resource_type varchar(100) NOT NULL,
                resource_id uuid,
                metadata json
            )
            """);
        AuditTestSchema.create(jdbcTemplate);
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
    void adminBookingRemainsPendingAndIdempotentUntilConfirmed() {
        UUID healerId = insertActiveHealer();
        LocalDate date = LocalDate.of(2099, 1, 10);
        jdbcTemplate.update("""
            INSERT INTO auralife.healer_daily_availability
                (healer_id, available_date, daily_capacity, time_slots, active)
            VALUES (?, ?, 1, JSON_ARRAY(? FORMAT JSON), true)
            """, healerId, date, "\"10:00\"");
        assertEquals(1, jdbcTemplate.queryForObject("""
            SELECT count(*) FROM auralife.healer_daily_availability
            WHERE healer_id = ? AND available_date = ?
            """, Integer.class, healerId, date));
        assertEquals("[\"10:00\"]", jdbcTemplate.queryForObject("""
            SELECT CAST(time_slots AS VARCHAR) FROM auralife.healer_daily_availability
            WHERE healer_id = ? AND available_date = ?
            """, String.class, healerId, date));
        var availability = bookingAvailabilityService.availability(healerId, date, date);
        assertEquals(java.util.List.of("10:00"), availability.getFirst().timeSlots());
        assertEquals(true, bookingAvailabilityService.validateBookingSlot(
            healerId, date.atTime(10, 0).atOffset(java.time.ZoneOffset.ofHoursMinutes(5, 30))
        ));
        Program program = program("admin-calendar-booking");
        String phone = "+1202555" + String.format(
            "%04d",
            Math.floorMod(UUID.randomUUID().hashCode(), 10_000)
        );
        GuestAppointmentRequest request = request(
            program.getSlug(), date.atTime(10, 0).atOffset(java.time.ZoneOffset.ofHoursMinutes(5, 30)).toString(),
            healerId, phone
        );
        UUID actorId = jdbcTemplate.queryForObject(
            "SELECT user_id FROM auralife.healers WHERE id = ?", UUID.class, healerId
        );
        String key = UUID.randomUUID().toString();

        var first = appointmentService.requestAdminAppointment(request, key, actorId);
        var retry = appointmentService.requestAdminAppointment(request, key, actorId);
        Appointment appointment = appointmentRepository.findById(first.appointmentId()).orElseThrow();

        assertEquals(first.appointmentId(), retry.appointmentId());
        assertEquals(AppointmentStatus.PENDING, appointment.getStatus());
        assertEquals("ADMIN", appointment.getRequestSource());
        assertEquals(BookingType.PAID, appointment.getBookingType());
        assertEquals(0, jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.therapy_sessions WHERE appointment_id = ?",
            Integer.class,
            appointment.getId()
        ));
        assertEquals(1, jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.appointments WHERE idempotency_key = ?",
            Integer.class,
            key
        ));
    }

    @Test
    void approvedPracticeHolidayBlocksBookingAvailability() {
        UUID healerId = insertActiveHealer();
        LocalDate date = LocalDate.of(2099, 2, 12);
        insertAvailability(healerId, date, "10:00");
        insertHoliday(healerId, "PRACTICE_HOLIDAY", "PRACTICE", date, date, null, null, null);

        assertEquals(false, bookingAvailabilityService.validateBookingSlot(
            healerId, date.atTime(10, 0).atOffset(ZoneOffset.ofHoursMinutes(5, 30))
        ));
    }

    @Test
    void healerLeaveAndPartialClosuresOnlyBlockOverlappingHealerSlots() {
        UUID leaveHealer = insertActiveHealer();
        UUID otherHealer = insertActiveHealer();
        LocalDate date = LocalDate.of(2099, 2, 13);
        insertAvailability(leaveHealer, date, "10:00", "14:00");
        insertAvailability(otherHealer, date, "10:00", "14:00");
        insertHoliday(leaveHealer, "HEALER_LEAVE", "SELECTED_HEALERS", date, date,
            LocalTime.of(13, 0), LocalTime.of(16, 0), leaveHealer);
        var tenOClock = date.atTime(10, 0).atOffset(ZoneOffset.ofHoursMinutes(5, 30));
        var twoOClock = date.atTime(14, 0).atOffset(ZoneOffset.ofHoursMinutes(5, 30));

        assertEquals(true, bookingAvailabilityService.validateBookingSlot(leaveHealer, tenOClock));
        assertEquals(false, bookingAvailabilityService.validateBookingSlot(leaveHealer, twoOClock));
        assertEquals(true, bookingAvailabilityService.validateBookingSlot(otherHealer, twoOClock));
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

    private void insertAvailability(UUID healerId, LocalDate date, String... slots) {
        String jsonSlots = String.join(", ", java.util.Collections.nCopies(slots.length, "? FORMAT JSON"));
        String sql = """
            INSERT INTO auralife.healer_daily_availability
                (healer_id, available_date, daily_capacity, time_slots, active)
            VALUES (?, ?, ?, JSON_ARRAY(%s), true)
            """.formatted(jsonSlots);
        List<Object> parameters = new ArrayList<>();
        parameters.add(healerId);
        parameters.add(date);
        parameters.add(slots.length);
        for (String slot : slots) parameters.add("\"" + slot + "\"");
        jdbcTemplate.update(sql, parameters.toArray());
    }

    private void insertHoliday(
        UUID healerId,
        String type,
        String scope,
        LocalDate startDate,
        LocalDate endDate,
        LocalTime startTime,
        LocalTime endTime,
        UUID affectedHealerId
    ) {
        UUID actorId = jdbcTemplate.queryForObject(
            "SELECT user_id FROM auralife.healers WHERE id = ?", UUID.class, healerId
        );
        UUID holidayId = UUID.randomUUID();
        jdbcTemplate.update("""
            INSERT INTO auralife.holiday_records (
                id, holiday_name, holiday_type, scope, approval_status, start_date, end_date,
                start_time, end_time, recurrence_weekday, description, internal_remarks,
                notification_required, created_by, created_at, updated_by, updated_at
            ) VALUES (?, 'Test holiday', ?, ?, 'APPROVED', ?, ?, ?, ?, NULL, NULL, NULL,
                      false, ?, now(), ?, now())
            """, holidayId, type, scope, startDate, endDate, startTime, endTime, actorId, actorId);
        if (affectedHealerId != null) {
            jdbcTemplate.update("""
                INSERT INTO auralife.holiday_record_healers (holiday_id, healer_id)
                VALUES (?, ?)
                """, holidayId, affectedHealerId);
        }
    }
}
