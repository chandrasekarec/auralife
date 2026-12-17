package com.auralife.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auralife.api.dto.HealingPlanFrequencyRequest;
import com.auralife.api.dto.HealingPlanMonthRequest;
import com.auralife.api.dto.HealingPlanPaymentRequest;
import com.auralife.api.dto.HealingPlanPaymentVerificationRequest;
import com.auralife.api.dto.HealingPlanScheduleBatchRequest;
import com.auralife.api.dto.HealingPlanScheduleItem;
import com.auralife.api.dto.HealingPlanScheduleRequest;
import com.auralife.api.dto.HealingPlanStatusRequest;
import com.auralife.api.dto.HealingPlanUpsertRequest;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.entity.Customer;
import com.auralife.api.entity.HealingPlanSessionStatus;
import com.auralife.api.entity.HealingPlanStatus;
import com.auralife.api.entity.PaymentMethod;
import com.auralife.api.entity.Program;
import com.auralife.api.entity.SessionType;
import com.auralife.api.entity.TherapySessionStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.AppointmentRepository;
import com.auralife.api.repository.CustomerRepository;
import com.auralife.api.repository.HealingPlanRepository;
import com.auralife.api.repository.HealingPlanSessionRepository;
import com.auralife.api.repository.ProgramRepository;
import com.auralife.api.repository.TherapySessionRepository;
import com.auralife.api.service.HealingPlanService;
import com.auralife.api.service.BookingAvailabilityService;
import com.auralife.api.time.IndiaTime;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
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
class HealingPlanTests {
    @Autowired
    private HealingPlanService healingPlanService;

    @Autowired
    private BookingAvailabilityService bookingAvailabilityService;

    @Autowired
    private HealingPlanRepository healingPlanRepository;

    @Autowired
    private HealingPlanSessionRepository healingPlanSessionRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private ProgramRepository programRepository;

    @Autowired
    private AppointmentRepository appointmentRepository;

    @Autowired
    private TherapySessionRepository therapySessionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearPlanTables() {
        PricingTestSchema.create(jdbcTemplate);
        AuditTestSchema.create(jdbcTemplate);
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.healer_daily_availability (
                healer_id uuid NOT NULL,
                available_date date NOT NULL,
                daily_capacity smallint NOT NULL,
                time_slots json NOT NULL,
                active boolean NOT NULL
            )
            """);
        jdbcTemplate.execute("DELETE FROM auralife.healing_plan_sessions");
        jdbcTemplate.execute("DELETE FROM auralife.payment_transactions");
        jdbcTemplate.execute("DELETE FROM auralife.payments");
        jdbcTemplate.execute("DELETE FROM auralife.healing_plans");
        jdbcTemplate.execute("DELETE FROM auralife.therapy_sessions");
        jdbcTemplate.execute("DELETE FROM auralife.appointment_consents");
        jdbcTemplate.execute("DELETE FROM auralife.appointment_status_history");
        jdbcTemplate.execute("DELETE FROM auralife.notification_deliveries");
        jdbcTemplate.execute("DELETE FROM auralife.appointment_slot_reservations");
        jdbcTemplate.execute("DELETE FROM auralife.appointments");
        jdbcTemplate.execute("DELETE FROM auralife.healer_availability");
        jdbcTemplate.execute("DELETE FROM auralife.healer_availability_exceptions");
        jdbcTemplate.execute("DELETE FROM auralife.healer_daily_availability");
    }

    @Test
    void customerFrequencyIsIndependentAndPaymentActivatesPlan() {
        UUID healerId = insertActiveHealer();
        Program program = program();
        Customer first = customer("first");
        Customer second = customer("second");

        var firstPlan = healingPlanService.upsert(first.getId(), upsertRequest(healerId, program, 7));
        var secondPlan = healingPlanService.upsert(second.getId(), upsertRequest(healerId, program, 10));
        healingPlanService.updateFrequency(firstPlan.id(), new HealingPlanFrequencyRequest(3));

        assertEquals(3, healingPlanRepository.findById(firstPlan.id()).orElseThrow().getMonthlyFrequency());
        assertEquals(10, healingPlanRepository.findById(secondPlan.id()).orElseThrow().getMonthlyFrequency());

        var payment = healingPlanService.createPayment(firstPlan.id(), new HealingPlanPaymentRequest(
            firstPlan.packageTotal(),
            "INR",
            PaymentMethod.MANUAL,
            "manual-payment-1"
        ));
        var activated = healingPlanService.verifyPayment(
            firstPlan.id(),
            payment.id(),
            new HealingPlanPaymentVerificationRequest("bank-ref-1"),
            UUID.randomUUID()
        );

        assertEquals(HealingPlanStatus.ACTIVE, activated.status());
        assertNotNull(activated.paymentVerifiedAt());
    }

    @Test
    void partialPaymentDoesNotActivatePlanUntilTheBalanceIsPaid() {
        UUID healerId = insertActiveHealer();
        Program program = program();
        Customer customer = customer("partial-payment");
        var plan = healingPlanService.upsert(customer.getId(), upsertRequest(healerId, program, 7));

        var firstPayment = healingPlanService.createPayment(plan.id(), new HealingPlanPaymentRequest(
            BigDecimal.valueOf(500), "INR", PaymentMethod.MANUAL, "partial-payment-one"
        ));
        var partial = healingPlanService.verifyPayment(
            plan.id(), firstPayment.id(),
            new HealingPlanPaymentVerificationRequest("partial-bank-ref-one"), UUID.randomUUID()
        );
        assertEquals(HealingPlanStatus.PENDING_PAYMENT, partial.status());
        assertEquals(plan.packageTotal().subtract(new BigDecimal("500.00")), partial.outstandingBalance());
        assertNull(partial.paymentVerifiedAt());

        var finalPayment = healingPlanService.createPayment(plan.id(), new HealingPlanPaymentRequest(
            partial.outstandingBalance(), "INR", PaymentMethod.MANUAL, "partial-payment-two"
        ));
        var fullyPaid = healingPlanService.verifyPayment(
            plan.id(), finalPayment.id(),
            new HealingPlanPaymentVerificationRequest("partial-bank-ref-two"), UUID.randomUUID()
        );
        assertEquals(HealingPlanStatus.ACTIVE, fullyPaid.status());
        assertNotNull(fullyPaid.paymentVerifiedAt());
    }

    @Test
    void monthlyGenerationIsIdempotentAndFrequencyDecreasePreservesSessions() {
        UUID healerId = insertActiveHealer();
        Program program = program();
        Customer customer = customer("monthly");
        var plan = healingPlanService.upsert(customer.getId(), upsertRequest(healerId, program, 7));
        var payment = healingPlanService.createPayment(plan.id(), new HealingPlanPaymentRequest(
            plan.packageTotal(),
            "INR",
            PaymentMethod.MANUAL,
            "manual-payment-2"
        ));
        healingPlanService.verifyPayment(
            plan.id(),
            payment.id(),
            new HealingPlanPaymentVerificationRequest("bank-ref-2"),
            UUID.randomUUID()
        );

        String yearMonth = YearMonth.now(IndiaTime.ZONE).plusMonths(1).toString();
        var firstGeneration = healingPlanService.createPendingMonth(
            plan.id(),
            new HealingPlanMonthRequest(yearMonth)
        );
        var secondGeneration = healingPlanService.createPendingMonth(
            plan.id(),
            new HealingPlanMonthRequest(yearMonth)
        );

        assertEquals(7, firstGeneration.size());
        assertEquals(7, secondGeneration.size());
        assertEquals(7, healingPlanSessionRepository.countByPlanIdAndPeriodMonth(
            plan.id(),
            YearMonth.parse(yearMonth).atDay(1)
        ));

        healingPlanService.updateFrequency(plan.id(), new HealingPlanFrequencyRequest(2));
        var afterDecrease = healingPlanService.createPendingMonth(
            plan.id(),
            new HealingPlanMonthRequest(yearMonth)
        );
        assertEquals(7, afterDecrease.size());
    }

    @Test
    void schedulingUsesIndiaTimeAndTracksPlanSessionStatus() {
        UUID healerId = insertActiveHealer();
        Program program = program();
        Customer customer = customer("schedule");
        var plan = healingPlanService.upsert(customer.getId(), upsertRequest(healerId, program, 7));
        var payment = healingPlanService.createPayment(plan.id(), new HealingPlanPaymentRequest(
            plan.packageTotal(),
            "INR",
            PaymentMethod.MANUAL,
            "manual-payment-3"
        ));
        healingPlanService.verifyPayment(
            plan.id(),
            payment.id(),
            new HealingPlanPaymentVerificationRequest("bank-ref-3"),
            UUID.randomUUID()
        );

        YearMonth month = YearMonth.now(IndiaTime.ZONE).plusMonths(1);
        var pending = healingPlanService.createPendingMonth(
            plan.id(),
            new HealingPlanMonthRequest(month.toString())
        );
        LocalDate date = month.atDay(2);
        insertAvailability(healerId, date);
        insertDailyAvailability(healerId, date, LocalTime.of(9, 0));
        assertEquals(
            List.of("09:00"),
            bookingAvailabilityService.availability(healerId, date, date).getFirst().timeSlots()
        );
        OffsetDateTime startAt = OffsetDateTime.of(date, LocalTime.of(9, 0), IndiaTime.OFFSET);
        var scheduled = healingPlanService.schedule(
            plan.id(),
            pending.getFirst().id(),
            new HealingPlanScheduleRequest(startAt)
        );

        assertEquals(HealingPlanSessionStatus.SCHEDULED, scheduled.status());
        assertTrue(scheduled.appointmentId() != null);
        assertEquals(
            AppointmentStatus.CONFIRMED,
            appointmentRepository.findById(scheduled.appointmentId()).orElseThrow().getStatus()
        );
        assertEquals(
            TherapySessionStatus.SCHEDULED,
            therapySessionRepository.findByAppointmentId(scheduled.appointmentId()).orElseThrow().getStatus()
        );

        LocalDate secondDate = month.atDay(3);
        insertAvailability(healerId, secondDate);
        insertDailyAvailability(healerId, secondDate, LocalTime.of(10, 0));
        OffsetDateTime secondStart = OffsetDateTime.of(secondDate, LocalTime.of(10, 0), IndiaTime.OFFSET);
        var secondScheduled = healingPlanService.schedule(
            plan.id(),
            pending.get(1).id(),
            new HealingPlanScheduleRequest(secondStart)
        );
        assertEquals(HealingPlanSessionStatus.SCHEDULED, secondScheduled.status());

        LocalDate rescheduledDate = month.atDay(4);
        insertAvailability(healerId, rescheduledDate);
        insertDailyAvailability(healerId, rescheduledDate, LocalTime.of(11, 0));
        OffsetDateTime rescheduledStart = OffsetDateTime.of(
            rescheduledDate,
            LocalTime.of(11, 0),
            IndiaTime.OFFSET
        );
        var rescheduled = healingPlanService.reschedule(
            plan.id(),
            pending.getFirst().id(),
            new HealingPlanScheduleRequest(rescheduledStart)
        );
        assertEquals(HealingPlanSessionStatus.RESCHEDULED, rescheduled.status());

        var completed = healingPlanService.updateStatus(
            plan.id(),
            pending.getFirst().id(),
            new HealingPlanStatusRequest(HealingPlanSessionStatus.COMPLETED)
        );
        assertEquals(HealingPlanSessionStatus.COMPLETED, completed.status());
        assertEquals(
            AppointmentStatus.COMPLETED,
            appointmentRepository.findById(completed.appointmentId()).orElseThrow().getStatus()
        );
        assertEquals(
            TherapySessionStatus.COMPLETED,
            therapySessionRepository.findByAppointmentId(completed.appointmentId()).orElseThrow().getStatus()
        );

        var cancelled = healingPlanService.updateStatus(
            plan.id(),
            pending.get(1).id(),
            new HealingPlanStatusRequest(HealingPlanSessionStatus.CANCELLED)
        );
        assertEquals(HealingPlanSessionStatus.CANCELLED, cancelled.status());

        assertThrows(ApiException.class, () -> healingPlanService.schedule(
            plan.id(),
            pending.get(2).id(),
            new HealingPlanScheduleRequest(rescheduledStart)
        ));

        healingPlanService.updateFrequency(plan.id(), new HealingPlanFrequencyRequest(1));
        assertEquals(
            HealingPlanSessionStatus.COMPLETED,
            healingPlanSessionRepository.findById(completed.id()).orElseThrow().getStatus()
        );
    }

    @Test
    void ramKumarCanScheduleEightIndependentSessions() {
        UUID healerId = insertActiveHealer();
        Program program = program();
        Customer ramKumar = customer("Ram Kumar");
        var plan = healingPlanService.upsert(
            ramKumar.getId(),
            upsertRequest(healerId, program, 8)
        );
        var payment = healingPlanService.createPayment(plan.id(), new HealingPlanPaymentRequest(
            plan.packageTotal(),
            "INR",
            PaymentMethod.MANUAL,
            "ram-kumar-payment"
        ));
        healingPlanService.verifyPayment(
            plan.id(),
            payment.id(),
            new HealingPlanPaymentVerificationRequest("ram-kumar-bank-reference"),
            UUID.randomUUID()
        );

        YearMonth month = YearMonth.now(IndiaTime.ZONE).plusMonths(1);
        var pending = healingPlanService.createPendingMonth(
            plan.id(),
            new HealingPlanMonthRequest(month.toString())
        );
        assertEquals(8, pending.size());

        List<HealingPlanScheduleItem> items = new java.util.ArrayList<>();
        for (int index = 0; index < 8; index++) {
            LocalDate date = month.atDay(index + 2);
            LocalTime time = LocalTime.of(9 + index / 2, (index % 2) * 30);
            insertAvailability(healerId, date);
            insertDailyAvailability(healerId, date, time);
            items.add(new HealingPlanScheduleItem(
                pending.get(index).id(),
                OffsetDateTime.of(date, time, IndiaTime.OFFSET)
            ));
        }

        var saved = healingPlanService.scheduleAll(
            plan.id(),
            new HealingPlanScheduleBatchRequest(items)
        );

        assertEquals(8, saved.size());
        assertEquals(8, saved.stream()
            .map(session -> session.appointmentId())
            .distinct()
            .count());
        assertEquals(8, saved.stream()
            .map(session -> session.scheduledStartAt())
            .distinct()
            .count());
        assertTrue(saved.stream().allMatch(session ->
            session.status() == HealingPlanSessionStatus.SCHEDULED
        ));
        assertEquals(8, appointmentRepository.findAll().stream()
            .filter(appointment -> appointment.getCustomer().getId().equals(ramKumar.getId()))
            .count());
        assertTrue(appointmentRepository.findAll().stream()
            .filter(appointment -> appointment.getCustomer().getId().equals(ramKumar.getId()))
            .allMatch(appointment -> "ADMIN".equals(appointment.getRequestSource())));

        healingPlanService.updateFrequency(plan.id(), new HealingPlanFrequencyRequest(3));
        assertEquals(8, healingPlanSessionRepository.countByPlanIdAndPeriodMonth(
            plan.id(),
            month.atDay(1)
        ));
    }

    private HealingPlanUpsertRequest upsertRequest(
        UUID healerId,
        Program program,
        int frequency
    ) {
        return new HealingPlanUpsertRequest(
            healerId,
            program.getId(),
            frequency,
            SessionType.ONLINE,
            LocalDate.now(IndiaTime.ZONE),
            null
        );
    }

    private Customer customer(String prefix) {
        String id = UUID.randomUUID().toString().substring(0, 8);
        return customerRepository.saveAndFlush(new Customer(
            null,
            prefix.equals("Ram Kumar") ? prefix : "Healing Plan " + prefix,
            "+1415555" + String.format("%06d", Math.floorMod((prefix + id).hashCode(), 1_000_000)),
            prefix + "@example.test"
        ));
    }

    private Program program() {
        String slug = "healing-plan-" + UUID.randomUUID().toString().substring(0, 8);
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
            """, userId, "healer-" + userId + "@example.test",
            "healer-" + userId + "@example.test", "hash");
        jdbcTemplate.update("""
            INSERT INTO auralife.healers
                (id, user_id, display_name, timezone, active, created_at, updated_at)
            VALUES (?, ?, 'Healing Plan Test Healer', 'Asia/Kolkata', true, now(), now())
            """, healerId, userId);
        return healerId;
    }

    private void insertAvailability(UUID healerId, LocalDate date) {
        jdbcTemplate.update("""
            INSERT INTO auralife.healer_availability
                (id, healer_id, weekday, start_time, end_time, timezone,
                 effective_from, effective_to, active, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, 'Asia/Kolkata', NULL, NULL, true, now(), now())
            """,
            UUID.randomUUID(),
            healerId,
            (short) (date.getDayOfWeek().getValue() % 7),
            LocalTime.of(8, 0),
            LocalTime.of(18, 0)
        );
    }

    private void insertDailyAvailability(
        UUID healerId,
        LocalDate date,
        LocalTime time
    ) {
        jdbcTemplate.update("""
            INSERT INTO auralife.healer_daily_availability
                (healer_id, available_date, daily_capacity, time_slots, active)
            VALUES (?, ?, 100, JSON_ARRAY(? FORMAT JSON), true)
            """,
            healerId,
            date,
            "\"" + time + "\""
        );
    }
}
