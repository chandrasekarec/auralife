package com.auralife.api.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.auralife.api.dto.HealingPlanFrequencyRequest;
import com.auralife.api.dto.HealingPlanMonthRequest;
import com.auralife.api.dto.HealingPlanPaymentRequest;
import com.auralife.api.dto.HealingPlanPaymentResponse;
import com.auralife.api.dto.HealingPlanPaymentVerificationRequest;
import com.auralife.api.dto.HealingPlanResponse;
import com.auralife.api.dto.HealingPlanScheduleBatchRequest;
import com.auralife.api.dto.HealingPlanScheduleItem;
import com.auralife.api.dto.HealingPlanScheduleRequest;
import com.auralife.api.dto.HealingPlanSessionResponse;
import com.auralife.api.dto.HealingPlanStatusRequest;
import com.auralife.api.dto.HealingPlanUpsertRequest;
import com.auralife.api.dto.MaintenanceTransitionRequest;
import com.auralife.api.entity.Appointment;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.entity.BookingType;
import com.auralife.api.entity.Customer;
import com.auralife.api.entity.Healer;
import com.auralife.api.entity.HealingPlan;
import com.auralife.api.entity.HealingPlanSession;
import com.auralife.api.entity.HealingPlanSessionStatus;
import com.auralife.api.entity.HealingPlanStatus;
import com.auralife.api.entity.Payment;
import com.auralife.api.entity.PaymentStatus;
import com.auralife.api.entity.PaymentTransaction;
import com.auralife.api.entity.Program;
import com.auralife.api.entity.TherapySession;
import com.auralife.api.entity.TherapySessionStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.AppointmentRepository;
import com.auralife.api.repository.CustomerRepository;
import com.auralife.api.repository.HealerRepository;
import com.auralife.api.repository.HealingPlanRepository;
import com.auralife.api.repository.HealingPlanSessionRepository;
import com.auralife.api.repository.PaymentRepository;
import com.auralife.api.repository.PaymentTransactionRepository;
import com.auralife.api.repository.ProgramRepository;
import com.auralife.api.repository.TherapySessionRepository;
import com.auralife.api.time.IndiaTime;

@Service
public class HealingPlanService {
    private static final int DEFAULT_MONTHLY_FREQUENCY = 7;

    private final HealingPlanRepository healingPlanRepository;
    private final HealingPlanSessionRepository healingPlanSessionRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final CustomerRepository customerRepository;
    private final HealerRepository healerRepository;
    private final ProgramRepository programRepository;
    private final AppointmentRepository appointmentRepository;
    private final TherapySessionRepository therapySessionRepository;
    private final AppointmentService appointmentService;
    private final BookingAvailabilityService bookingAvailabilityService;
    private final PricingService pricingService;
    private final JdbcTemplate jdbcTemplate;
    private final NotificationService notifications;
    private final AuditTrailService audit;

    public HealingPlanService(
        HealingPlanRepository healingPlanRepository,
        HealingPlanSessionRepository healingPlanSessionRepository,
        PaymentRepository paymentRepository,
        PaymentTransactionRepository paymentTransactionRepository,
        CustomerRepository customerRepository,
        HealerRepository healerRepository,
        ProgramRepository programRepository,
        AppointmentRepository appointmentRepository,
        TherapySessionRepository therapySessionRepository,
        AppointmentService appointmentService,
        BookingAvailabilityService bookingAvailabilityService,
        PricingService pricingService,
        JdbcTemplate jdbcTemplate,
        NotificationService notifications,
        AuditTrailService audit
    ) {
        this.healingPlanRepository = healingPlanRepository;
        this.healingPlanSessionRepository = healingPlanSessionRepository;
        this.paymentRepository = paymentRepository;
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.customerRepository = customerRepository;
        this.healerRepository = healerRepository;
        this.programRepository = programRepository;
        this.appointmentRepository = appointmentRepository;
        this.therapySessionRepository = therapySessionRepository;
        this.appointmentService = appointmentService;
        this.bookingAvailabilityService = bookingAvailabilityService;
        this.pricingService = pricingService;
        this.jdbcTemplate = jdbcTemplate;
        this.notifications = notifications;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<HealingPlanResponse> list() {
        return healingPlanRepository.findAllByOrderByCreatedAtDesc().stream()
            .map(HealingPlanResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public HealingPlanResponse getByCustomer(UUID customerId) {
        return HealingPlanResponse.from(healingPlanRepository.findByCustomerId(customerId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "HEALING_PLAN_NOT_FOUND",
                "Healing plan was not found for this customer."
            )));
    }

    @Transactional
    public HealingPlanResponse upsert(UUID customerId, HealingPlanUpsertRequest request) {
        validateDates(request.startsOn(), request.endsOn());
        Customer customer = customerRepository.findById(customerId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "CUSTOMER_NOT_FOUND",
                "Customer was not found."
            ));
        Healer healer = activeHealer(request.healerId());
        Program program = activeProgram(request.programId());
        HealingPlan plan = healingPlanRepository.findByCustomerIdForUpdate(customerId)
            .orElse(null);
        boolean created = plan == null;
        Map<String, Object> previous = plan == null ? null : Map.of(
            "status", plan.getStatus().name(),
            "monthlyFrequency", plan.getMonthlyFrequency(),
            "healerId", plan.getHealer().getId(),
            "programId", plan.getProgram().getId());
        if (plan == null) {
            int frequency = request.monthlyFrequency() > 0
                ? request.monthlyFrequency()
                : DEFAULT_MONTHLY_FREQUENCY;
            plan = healingPlanRepository.save(new HealingPlan(
                customer,
                healer,
                program,
                frequency,
                request.sessionType(),
                request.startsOn(),
                request.endsOn()
            ));
            plan.setPackageTotal(pricingService.createPackageSnapshot(
                plan.getId(), frequency, request.sessionType().name()
            ));
            plan.setOutstandingBalance(plan.getPackageTotal());
        } else {
            plan.setHealer(healer);
            plan.setProgram(program);
            plan.setMonthlyFrequency(request.monthlyFrequency());
            plan.setSessionType(request.sessionType());
            plan.setStartsOn(request.startsOn());
            plan.setEndsOn(request.endsOn());
            if (plan.getPackageTotal() == null) {
                plan.setPackageTotal(pricingService.createPackageSnapshot(
                    plan.getId(), request.monthlyFrequency(), request.sessionType().name()
                ));
                plan.setOutstandingBalance(plan.getPackageTotal());
            }
            if (plan.getStatus() == HealingPlanStatus.CANCELLED) {
                plan.setStatus(HealingPlanStatus.PENDING_PAYMENT);
                plan.setPaymentVerifiedAt(null);
            }
            healingPlanRepository.save(plan);
        }
        audit.record(null, created ? "HEALING_PLAN_CREATED" : "HEALING_PLAN_UPDATED",
            "HEALING_PLAN", plan.getId(), previous,
            Map.of("status", plan.getStatus().name(),
                "monthlyFrequency", plan.getMonthlyFrequency(),
                "healerId", plan.getHealer().getId(),
                "programId", plan.getProgram().getId()),
            null, "SUCCESS", null, null, null);
        return HealingPlanResponse.from(plan);
    }

    @Transactional
    public HealingPlanResponse updateFrequency(UUID planId, HealingPlanFrequencyRequest request) {
        HealingPlan plan = planForUpdate(planId);
        int previousFrequency = plan.getMonthlyFrequency();
        plan.setMonthlyFrequency(request.monthlyFrequency());
        healingPlanRepository.save(plan);
        audit.record(null, "HEALING_PLAN_FREQUENCY_UPDATED", "HEALING_PLAN", planId,
            Map.of("monthlyFrequency", previousFrequency),
            Map.of("monthlyFrequency", plan.getMonthlyFrequency()), null, "SUCCESS",
            null, null, null);
        return HealingPlanResponse.from(plan);
    }

    @Transactional
    public HealingPlanPaymentResponse createPayment(
        UUID planId,
        HealingPlanPaymentRequest request
    ) {
        HealingPlan plan = planForUpdate(planId);
        if (plan.getStatus() == HealingPlanStatus.CANCELLED) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "PACKAGE_CANCELLED",
                "Cancelled packages cannot receive payments."
            );
        }
        java.math.BigDecimal packageTotal = plan.getPackageTotal() == null
            ? java.math.BigDecimal.ZERO
            : plan.getPackageTotal();
        java.math.BigDecimal totalPaid = plan.getTotalPaid() == null
            ? java.math.BigDecimal.ZERO
            : plan.getTotalPaid();
        java.math.BigDecimal pendingPayments = jdbcTemplate.queryForObject("""
            SELECT COALESCE(sum(amount),0) FROM auralife.payments
            WHERE healing_plan_id=? AND status='PENDING'
            """, java.math.BigDecimal.class, planId);
        java.math.BigDecimal remaining = packageTotal.subtract(totalPaid)
            .subtract(pendingPayments).max(java.math.BigDecimal.ZERO);
        if (remaining.signum() == 0 || request.amount().compareTo(remaining) > 0) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "PAYMENT_EXCEEDS_PACKAGE_BALANCE",
                "Payment amount exceeds the package outstanding balance."
            );
        }
        String currency = request.currency().trim().toUpperCase();
        String reference = request.paymentReference() == null
            ? null
            : request.paymentReference().trim();
        if (reference != null && reference.isBlank()) {
            reference = null;
        }
        if (reference == null) {
            do {
                reference = "AL-PAY-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
            } while (paymentRepository.existsByPaymentReference(reference));
        } else if (paymentRepository.existsByPaymentReference(reference)) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "PAYMENT_REFERENCE_EXISTS",
                "A payment with this reference already exists."
            );
        }
        Payment payment = paymentRepository.save(new Payment(
            plan.getCustomer(),
            plan,
            request.amount(),
            currency,
            request.paymentMethod(),
            reference
        ));
        healingPlanRepository.save(plan);
        audit.record(null, "HEALING_PLAN_PAYMENT_CREATED", "HEALING_PLAN", planId, null,
            Map.of("paymentId", payment.getId(), "amount", payment.getAmount(),
                "currency", payment.getCurrency(), "status", payment.getStatus().name()),
            null, "SUCCESS", null, null, null);
        return HealingPlanPaymentResponse.from(payment);
    }

    @Transactional
    public HealingPlanResponse verifyPayment(
        UUID planId,
        UUID paymentId,
        HealingPlanPaymentVerificationRequest request,
        UUID actorId
    ) {
        HealingPlan plan = planForUpdate(planId);
        HealingPlanStatus previousStatus = plan.getStatus();
        java.math.BigDecimal previousPaid = plan.getTotalPaid();
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "PAYMENT_NOT_FOUND",
                "Payment was not found."
            ));
        if (payment.getHealingPlan() == null || !payment.getHealingPlan().getId().equals(planId)) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "PAYMENT_PLAN_MISMATCH",
                "Payment does not belong to this healing plan."
            );
        }
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "PAYMENT_ALREADY_VERIFIED",
                "Payment is no longer pending."
            );
        }
        OffsetDateTime now = OffsetDateTime.now(IndiaTime.ZONE);
        payment.setStatus(PaymentStatus.PAID);
        payment.setPaidAt(now);
        paymentRepository.save(payment);
        java.math.BigDecimal paid = plan.getTotalPaid() == null
            ? java.math.BigDecimal.ZERO
            : plan.getTotalPaid();
        java.math.BigDecimal newPaid = paid.add(payment.getAmount());
        plan.setTotalPaid(newPaid);
        java.math.BigDecimal target = plan.getPackageTotal() == null
            ? newPaid
            : plan.getPackageTotal();
        plan.setOutstandingBalance(target.subtract(newPaid).max(java.math.BigDecimal.ZERO));
        paymentTransactionRepository.save(new PaymentTransaction(
            payment,
            payment.getAmount(),
            payment.getCurrency(),
            request.transactionReference().trim(),
            "VERIFIED",
            actorId
        ));
        boolean fullyPaid = newPaid.compareTo(target) >= 0;
        plan.setStatus(fullyPaid ? HealingPlanStatus.ACTIVE : HealingPlanStatus.PENDING_PAYMENT);
        plan.setPaymentVerifiedAt(fullyPaid ? now : null);
        audit.record(actorId, "HEALING_PLAN_PAYMENT_VERIFIED", "HEALING_PLAN", planId,
            Map.of("status", previousStatus.name(),
                "totalPaid", previousPaid == null ? java.math.BigDecimal.ZERO : previousPaid),
            Map.of("status", plan.getStatus().name(), "totalPaid", newPaid,
                "paymentId", paymentId), request.transactionReference(), "SUCCESS",
            null, null, null);
        healingPlanRepository.save(plan);
        if (fullyPaid) {
            notifications.enqueueCustomerEvent(
                plan.getCustomer().getId(), plan.getCustomer().getFullName(),
                plan.getCustomer().getGuestEmail(), plan.getCustomer().getPhoneE164(),
                plan.getCaseEpisodeId(), plan.getId(), "HEALING_PLAN",
                "HEALING_PACKAGE_ACTIVATED", "Healing package activated",
                "Dear " + plan.getCustomer().getFullName()
                    + ", your AuraLife healing package has been activated.",
                "package-activation:" + plan.getId(),
                java.util.Map.of("customerName", plan.getCustomer().getFullName(),
                    "bookingId", plan.getId().toString()));
        }
        return HealingPlanResponse.from(plan);
    }

    @Transactional
    public List<HealingPlanSessionResponse> createPendingMonth(
        UUID planId,
        HealingPlanMonthRequest request
    ) {
        HealingPlan plan = planForUpdate(planId);
        ensureActive(plan);
        LocalDate periodMonth = parsePeriodMonth(request.yearMonth());
        validatePeriodMonth(plan, periodMonth);
        List<HealingPlanSession> existing = healingPlanSessionRepository
            .findByPlanIdAndPeriodMonthOrderBySlotIndexAsc(planId, periodMonth);
        int toCreate = Math.max(0, plan.getMonthlyFrequency() - existing.size());
        int nextSlot = 1;
        for (HealingPlanSession session : existing) {
            if (session != null) {
                nextSlot = Math.max(nextSlot, session.getSlotIndex() + 1);
            }
        }
        for (int index = 0; index < toCreate; index++) {
            healingPlanSessionRepository.save(new HealingPlanSession(
                plan,
                periodMonth,
                nextSlot + index
            ));
        }
        if (toCreate > 0) {
            audit.record(null, "HEALING_PLAN_SESSIONS_CREATED", "HEALING_PLAN", planId,
                Map.of("sessionCount", existing.size()),
                Map.of("sessionCount", existing.size() + toCreate,
                    "periodMonth", periodMonth), null, "SUCCESS", null, null, null);
        }
        return healingPlanSessionRepository
            .findByPlanIdAndPeriodMonthOrderBySlotIndexAsc(planId, periodMonth)
            .stream()
            .map(HealingPlanSessionResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<HealingPlanSessionResponse> sessions(UUID planId) {
        planForRead(planId);
        return healingPlanSessionRepository.findAll().stream()
            .filter(session -> session.getPlan().getId().equals(planId))
            .sorted((left, right) -> {
                int monthComparison = left.getPeriodMonth().compareTo(right.getPeriodMonth());
                return monthComparison != 0
                    ? monthComparison
                    : Integer.compare(left.getSlotIndex(), right.getSlotIndex());
            })
            .map(HealingPlanSessionResponse::from)
            .toList();
    }

    @Transactional
    public HealingPlanSessionResponse schedule(
        UUID planId,
        UUID sessionId,
        HealingPlanScheduleRequest request
    ) {
        HealingPlanSession session = sessionForUpdate(planId, sessionId);
        ensureActive(session.getPlan());
        if (session.getStatus() != HealingPlanSessionStatus.PENDING) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "HEALING_SESSION_NOT_PENDING",
                "Only pending healing sessions can be scheduled."
            );
        }
        OffsetDateTime startAt = normalizeScheduleTime(request.scheduledStartAt());
        validateSessionMonth(session, startAt);
        ensureNoDuplicateStart(planId, startAt, null);
        Appointment appointment = createAppointment(session, startAt);
        session.setAppointment(appointment);
        session.setScheduledStartAt(startAt);
        session.setScheduledEndAt(appointment.getScheduledEndAt());
        session.setStatus(HealingPlanSessionStatus.SCHEDULED);
        healingPlanSessionRepository.save(session);
        audit.record(null, "HEALING_SESSION_SCHEDULED", "HEALING_PLAN", planId,
            Map.of("sessionId", sessionId, "status", "PENDING"),
            Map.of("sessionId", sessionId, "status", "SCHEDULED",
                "appointmentId", appointment.getId(), "scheduledStartAt", startAt),
            null, "SUCCESS", null, null, null);
        return HealingPlanSessionResponse.from(session);
    }

    @Transactional
    public HealingPlanSessionResponse updateStatus(
        UUID planId,
        UUID sessionId,
        HealingPlanStatusRequest request
    ) {
        HealingPlanSession session = sessionForUpdate(planId, sessionId);
        Appointment appointment = session.getAppointment();
        if (appointment == null) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "HEALING_SESSION_NOT_SCHEDULED",
                "Schedule the healing session before changing its status."
            );
        }
        HealingPlanSessionStatus previousStatus = session.getStatus();
        switch (request.status()) {
            case COMPLETED -> complete(session, appointment);
            case CANCELLED -> cancel(session, appointment);
            case MISSED -> miss(session, appointment);
            case RESCHEDULED -> throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "RESCHEDULE_TIME_REQUIRED",
                "Use the schedule endpoint with a new start time to reschedule."
            );
            case PENDING, SCHEDULED -> throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "INVALID_HEALING_SESSION_STATUS",
                "The requested status is not supported by this endpoint."
            );
        }
        audit.record(null, "HEALING_SESSION_STATUS_CHANGED", "HEALING_PLAN", planId,
            Map.of("sessionId", sessionId, "status", previousStatus.name()),
            Map.of("sessionId", sessionId, "status", session.getStatus().name()),
            null, "SUCCESS", null, null, null);
        return HealingPlanSessionResponse.from(session);
    }

    @Transactional
    public HealingPlanResponse transitionToMaintenance(
        UUID planId,
        MaintenanceTransitionRequest request
    ) {
        HealingPlan plan = planForUpdate(planId);
        int previousFrequency = plan.getMonthlyFrequency();
        if (plan.getActiveSessionCount() < 7) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "MAINTENANCE_CHECKPOINT_NOT_REACHED",
                "Maintenance is available only after at least 7 completed active sessions."
            );
        }
        int frequency = switch (request.plan()) {
            case "PLAN_A" -> 4;
            case "PLAN_B" -> 3;
            case "PLAN_C" -> 2;
            default -> throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "INVALID_MAINTENANCE_PLAN",
                "Maintenance plan must be PLAN_A, PLAN_B, or PLAN_C."
            );
        };
        plan.setMaintenancePlan(request.plan());
        plan.setLifecycleStage("MAINTENANCE");
        plan.setMonthlyFrequency(frequency);
        plan.setStartsOn(request.startsOn());
        plan.setPackageTotal(pricingService.createMaintenanceSnapshot(plan.getId(), frequency));
        plan.setOutstandingBalance(plan.getPackageTotal().subtract(
            plan.getTotalPaid() == null ? java.math.BigDecimal.ZERO : plan.getTotalPaid()
        ).max(java.math.BigDecimal.ZERO));
        healingPlanRepository.save(plan);
        audit.record(null, "HEALING_PLAN_TRANSITIONED_TO_MAINTENANCE", "HEALING_PLAN", planId,
            Map.of("monthlyFrequency", previousFrequency),
            Map.of("monthlyFrequency", plan.getMonthlyFrequency(),
                "lifecycleStage", plan.getLifecycleStage(), "maintenancePlan", request.plan()),
            null, "SUCCESS", null, null, null);
        return HealingPlanResponse.from(plan);
    }

    @Transactional
    public HealingPlanSessionResponse reschedule(
        UUID planId,
        UUID sessionId,
        HealingPlanScheduleRequest request
    ) {
        HealingPlanSession session = sessionForUpdate(planId, sessionId);
        ensureActive(session.getPlan());
        if (session.getStatus() != HealingPlanSessionStatus.SCHEDULED
            && session.getStatus() != HealingPlanSessionStatus.RESCHEDULED) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "HEALING_SESSION_NOT_RESCHEDULABLE",
                "Only scheduled or rescheduled healing sessions can be rescheduled."
            );
        }
        Appointment appointment = session.getAppointment();
        if (appointment == null) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "HEALING_SESSION_NOT_SCHEDULED",
                "The healing session is not scheduled."
            );
        }
        OffsetDateTime startAt = normalizeScheduleTime(request.scheduledStartAt());
        HealingPlanSessionStatus previousStatus = session.getStatus();
        OffsetDateTime previousStartAt = session.getScheduledStartAt();
        validateSessionMonth(session, startAt);
        ensureNoDuplicateStart(planId, startAt, session.getId());
        validateSlot(session.getPlan().getHealer().getId(), startAt, session.getPlan().getProgram(), appointment.getId());
        appointment.setStatus(AppointmentStatus.RESCHEDULED);
        appointment.setScheduledStartAt(startAt);
        appointment.setScheduledEndAt(endAt(session.getPlan().getProgram(), startAt));
        appointmentRepository.save(appointment);
        therapySessionRepository.findByAppointmentId(appointment.getId())
            .ifPresent(therapySession -> therapySession.setStatus(TherapySessionStatus.SCHEDULED));
        session.setScheduledStartAt(startAt);
        session.setScheduledEndAt(appointment.getScheduledEndAt());
        session.setStatus(HealingPlanSessionStatus.RESCHEDULED);
        healingPlanSessionRepository.save(session);
        audit.record(null, "HEALING_SESSION_RESCHEDULED", "HEALING_PLAN", planId,
            Map.of("sessionId", sessionId, "status", previousStatus.name(),
                "scheduledStartAt", previousStartAt),
            Map.of("sessionId", sessionId, "status", "RESCHEDULED",
                "scheduledStartAt", startAt), null, "SUCCESS", null, null, null);
        return HealingPlanSessionResponse.from(session);
    }

    @Transactional
    public List<HealingPlanSessionResponse> autoSchedule(
        UUID planId,
        HealingPlanScheduleRequest request
    ) {
        HealingPlan plan = planForUpdate(planId);
        ensureActive(plan);
        List<HealingPlanSession> pending = healingPlanSessionRepository
            .findAll().stream()
            .filter(session -> session.getPlan().getId().equals(planId))
            .filter(session -> session.getStatus() == HealingPlanSessionStatus.PENDING)
            .sorted((left, right) -> {
                int month = left.getPeriodMonth().compareTo(right.getPeriodMonth());
                return month != 0 ? month : Integer.compare(left.getSlotIndex(), right.getSlotIndex());
            })
            .limit(Math.min(18 - plan.getActiveSessionCount(), 18))
            .toList();
        if (pending.isEmpty()) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "NO_PENDING_HEALING_SESSIONS",
                "Create pending sessions before automatic scheduling."
            );
        }
        OffsetDateTime cursor = normalizeScheduleTime(request.scheduledStartAt());
        List<HealingPlanScheduleItem> items = new ArrayList<>();
        for (int index = 0; index < pending.size(); index++) {
            if (index > 0) {
                int gapDays;
                if (plan.getActiveSessionCount() == 0 && index < 3) {
                    gapDays = 1;
                } else {
                    gapDays = 2;
                }
                cursor = cursor.plusDays(gapDays);
            }
            cursor = nextOpenBusinessSlot(cursor, plan.getHealer().getId());
            items.add(new HealingPlanScheduleItem(pending.get(index).getId(), cursor));
        }
        return scheduleAll(planId, new HealingPlanScheduleBatchRequest(items));
    }

    @Transactional
    public List<HealingPlanSessionResponse> scheduleAll(
        UUID planId,
        HealingPlanScheduleBatchRequest request
    ) {
        HealingPlan plan = planForUpdate(planId);
        ensureActive(plan);
        List<HealingPlanSessionResponse> response = new ArrayList<>();
        Set<UUID> seenSessionIds = new HashSet<>();
        for (HealingPlanScheduleItem item : request.sessions()) {
            if (!seenSessionIds.add(item.sessionId())) {
                throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "DUPLICATE_HEALING_SESSION_ITEM",
                    "A healing session cannot appear more than once in a batch."
                );
            }
            HealingPlanSession session = sessionForUpdate(planId, item.sessionId());
            HealingPlanSessionResponse saved = switch (session.getStatus()) {
                case PENDING -> schedule(
                    planId,
                    item.sessionId(),
                    new HealingPlanScheduleRequest(item.scheduledStartAt())
                );
                case SCHEDULED, RESCHEDULED -> reschedule(
                    planId,
                    item.sessionId(),
                    new HealingPlanScheduleRequest(item.scheduledStartAt())
                );
                case COMPLETED, MISSED, CANCELLED -> throw new ApiException(
                    HttpStatus.CONFLICT,
                    "HEALING_SESSION_NOT_EDITABLE",
                    "Completed and cancelled sessions cannot be rescheduled."
                );
            };
            response.add(saved);
        }
        return response;
    }

    private void complete(HealingPlanSession session, Appointment appointment) {
        if (session.getStatus() != HealingPlanSessionStatus.SCHEDULED
            && session.getStatus() != HealingPlanSessionStatus.RESCHEDULED) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "INVALID_HEALING_SESSION_TRANSITION",
                "Only scheduled or rescheduled sessions can be completed."
            );
        }
        session.setStatus(HealingPlanSessionStatus.COMPLETED);
        appointment.setStatus(AppointmentStatus.COMPLETED);
        appointmentRepository.save(appointment);
        therapySessionRepository.findByAppointmentId(appointment.getId())
            .ifPresent(therapySession -> therapySession.setStatus(TherapySessionStatus.COMPLETED));
        healingPlanSessionRepository.save(session);
        HealingPlan plan = session.getPlan();
        if (plan.getMaintenancePlan() == null) {
            short completedCount = (short) (plan.getActiveSessionCount() + 1);
            plan.setActiveSessionCount((short) Math.min(completedCount, 18));
            plan.setLifecycleStage(switch (plan.getActiveSessionCount()) {
                case 7 -> "STEP_1";
                case 12 -> "STEP_2";
                case 15 -> "STEP_3";
                case 17 -> "FINAL";
                case 18 -> "COMPLETE";
                default -> plan.getLifecycleStage();
            });
            plan.setMonthlyFrequency(nextPackageSize(plan.getActiveSessionCount(), plan.getMonthlyFrequency()));
            healingPlanRepository.save(plan);
        }
    }

    private int nextPackageSize(short count, int currentFrequency) {
        if (count == 7) return 5;
        if (count == 12) return 3;
        if (count == 15) return 2;
        if (count == 17) return 1;
        return currentFrequency;
    }

    private void miss(HealingPlanSession session, Appointment appointment) {
        if (session.getStatus() != HealingPlanSessionStatus.SCHEDULED
            && session.getStatus() != HealingPlanSessionStatus.RESCHEDULED) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "INVALID_HEALING_SESSION_TRANSITION",
                "Only scheduled or rescheduled sessions can be marked missed."
            );
        }
        session.setStatus(HealingPlanSessionStatus.MISSED);
        appointmentRepository.findById(appointment.getId()).ifPresent(saved -> {
            saved.setStatus(AppointmentStatus.CANCELLED);
            appointmentRepository.save(saved);
        });
        therapySessionRepository.findByAppointmentId(appointment.getId())
            .ifPresent(therapySession -> therapySession.setStatus(TherapySessionStatus.MISSED));
        healingPlanSessionRepository.save(session);
        shiftRemainingDatesForward(session);
    }

    private void shiftRemainingDatesForward(HealingPlanSession missed) {
        OffsetDateTime missedStart = missed.getScheduledStartAt();
        if (missedStart == null) return;
        for (HealingPlanSession remaining : healingPlanSessionRepository
            .findAllByPlanIdAndScheduledStartAtAfter(missed.getPlan().getId(), missedStart)) {
            if (remaining.getStatus() != HealingPlanSessionStatus.SCHEDULED
                && remaining.getStatus() != HealingPlanSessionStatus.RESCHEDULED) continue;
            OffsetDateTime shifted = remaining.getScheduledStartAt().plusDays(1);
            shifted = nextOpenBusinessSlot(shifted, remaining.getPlan().getHealer().getId());
            remaining.setScheduledStartAt(shifted);
            remaining.setScheduledEndAt(shifted.plusMinutes(
                remaining.getPlan().getProgram().getSessionDurationMinutes()));
            if (remaining.getAppointment() != null) {
                remaining.getAppointment().setStatus(AppointmentStatus.RESCHEDULED);
                remaining.getAppointment().setScheduledStartAt(shifted);
                remaining.getAppointment().setScheduledEndAt(remaining.getScheduledEndAt());
                appointmentRepository.save(remaining.getAppointment());
            }
            remaining.setStatus(HealingPlanSessionStatus.RESCHEDULED);
            healingPlanSessionRepository.save(remaining);
        }
    }

    private OffsetDateTime nextOpenBusinessSlot(OffsetDateTime startAt, UUID healerId) {
        OffsetDateTime candidate = startAt;
        for (int index = 0; index < 31; index++) {
            LocalDate date = candidate.atZoneSameInstant(IndiaTime.ZONE).toLocalDate();
            try {
                Integer holidayCount = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM auralife.holiday_dates WHERE holiday_date = ?",
                    Integer.class,
                    date
                );
                if (holidayCount != null && holidayCount == 0) {
                    return candidate;
                }
            } catch (DataAccessException exception) {
                return candidate;
            }
            candidate = candidate.plusDays(1);
        }
        throw new ApiException(
            HttpStatus.CONFLICT,
            "NO_OPEN_SCHEDULE_DATE",
            "No open schedule date was found within the next 31 days."
        );
    }

    private void cancel(HealingPlanSession session, Appointment appointment) {
        if (session.getStatus() != HealingPlanSessionStatus.SCHEDULED
            && session.getStatus() != HealingPlanSessionStatus.RESCHEDULED) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "INVALID_HEALING_SESSION_TRANSITION",
                "Only scheduled or rescheduled sessions can be cancelled."
            );
        }
        session.setStatus(HealingPlanSessionStatus.CANCELLED);
        appointment.setStatus(AppointmentStatus.CANCELLED);
        appointmentRepository.save(appointment);
        therapySessionRepository.findByAppointmentId(appointment.getId())
            .ifPresent(therapySession -> therapySession.setStatus(TherapySessionStatus.CANCELLED));
        healingPlanSessionRepository.save(session);
    }

    private Appointment createAppointment(HealingPlanSession session, OffsetDateTime startAt) {
        HealingPlan plan = session.getPlan();
        OffsetDateTime endAt = endAt(plan.getProgram(), startAt);
        validateSlot(plan.getHealer().getId(), startAt, plan.getProgram(), null);
        Appointment appointment = new Appointment(
            plan.getCustomer(),
            plan.getProgram(),
            startAt,
            IndiaTime.ZONE_ID,
            plan.getSessionType(),
            "ADMIN",
            "healing-plan-session-" + session.getId(),
            fingerprint(session.getId(), startAt),
            BookingType.PAID
        );
        appointment.setHealerId(plan.getHealer().getId());
        appointment.setCaseEpisodeId(plan.getCaseEpisodeId());
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointment.setScheduledStartAt(startAt);
        appointment.setScheduledEndAt(endAt);
        Appointment saved = appointmentRepository.save(appointment);
        therapySessionRepository.save(new TherapySession(saved, plan.getProgram().getSessionDurationMinutes()));
        return saved;
    }

    private void validateSlot(
        UUID healerId,
        OffsetDateTime startAt,
        Program program,
        UUID excludedAppointmentId
    ) {
        Short duration = program.getSessionDurationMinutes();
        if (duration == null || duration < 1) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "PROGRAM_DURATION_NOT_CONFIGURED",
                "Configure a session duration for the program before scheduling it."
            );
        }
        appointmentService.validateScheduleSlot(
            healerId,
            startAt,
            startAt.plusMinutes(duration),
            excludedAppointmentId
        );
        if (!bookingAvailabilityService.validateBookingSlot(
            healerId,
            startAt,
            excludedAppointmentId
        )) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "SLOT_UNAVAILABLE",
                "The selected date and time are not available."
            );
        }
    }

    private OffsetDateTime endAt(Program program, OffsetDateTime startAt) {
        Short duration = program.getSessionDurationMinutes();
        if (duration == null || duration < 1) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "PROGRAM_DURATION_NOT_CONFIGURED",
                "Configure a session duration for the program before scheduling it."
            );
        }
        return startAt.plusMinutes(duration);
    }

    private OffsetDateTime normalizeScheduleTime(OffsetDateTime requestedStartAt) {
        if (!IndiaTime.OFFSET.equals(requestedStartAt.getOffset())) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "UNSUPPORTED_TIMEZONE",
                "Healing session timestamps must include the IST offset +05:30."
            );
        }
        OffsetDateTime startAt = IndiaTime.normalize(requestedStartAt);
        if (!startAt.isAfter(OffsetDateTime.now(IndiaTime.ZONE))) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "SCHEDULE_MUST_BE_FUTURE",
                "Healing session time must be in the future."
            );
        }
        return startAt;
    }

    private void validateSessionMonth(HealingPlanSession session, OffsetDateTime startAt) {
        LocalDate localDate = startAt.atZoneSameInstant(IndiaTime.ZONE).toLocalDate();
        if (!localDate.withDayOfMonth(1).equals(session.getPeriodMonth())) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "HEALING_SESSION_MONTH_MISMATCH",
                "The selected date must be within the healing plan month."
            );
        }
    }

    private void ensureNoDuplicateStart(
        UUID planId,
        OffsetDateTime startAt,
        UUID excludedSessionId
    ) {
        if (healingPlanSessionRepository.existsByPlanIdAndScheduledStartAt(planId, startAt)) {
            if (excludedSessionId == null) {
                throw new ApiException(
                    HttpStatus.CONFLICT,
                    "HEALING_SESSION_DUPLICATE",
                    "A healing session already exists at this time."
                );
            }
            HealingPlanSession current = healingPlanSessionRepository.findById(excludedSessionId).orElseThrow();
            if (!startAt.equals(current.getScheduledStartAt())) {
                throw new ApiException(
                    HttpStatus.CONFLICT,
                    "HEALING_SESSION_DUPLICATE",
                    "A healing session already exists at this time."
                );
            }
        }
    }

    private HealingPlan planForUpdate(UUID planId) {
        return healingPlanRepository.findByIdForUpdate(planId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "HEALING_PLAN_NOT_FOUND",
                "Healing plan was not found."
            ));
    }

    private HealingPlan planForRead(UUID planId) {
        return healingPlanRepository.findById(planId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "HEALING_PLAN_NOT_FOUND",
                "Healing plan was not found."
            ));
    }

    private HealingPlanSession sessionForUpdate(UUID planId, UUID sessionId) {
        HealingPlanSession session = healingPlanSessionRepository.findByIdForUpdate(sessionId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "HEALING_SESSION_NOT_FOUND",
                "Healing session was not found."
            ));
        if (!session.getPlan().getId().equals(planId)) {
            throw new ApiException(
                HttpStatus.NOT_FOUND,
                "HEALING_SESSION_NOT_FOUND",
                "Healing session was not found for this plan."
            );
        }
        return session;
    }

    private Healer activeHealer(UUID healerId) {
        return healerRepository.findActiveByIdForUpdate(healerId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "ACTIVE_HEALER_NOT_FOUND",
                "Active healer was not found."
            ));
    }

    private Program activeProgram(UUID programId) {
        Program program = programRepository.findById(programId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "PROGRAM_NOT_FOUND",
                "Program was not found."
            ));
        if (!program.isActive() || !program.isPublished()) {
            throw new ApiException(
                HttpStatus.NOT_FOUND,
                "PROGRAM_NOT_FOUND",
                "Published program was not found."
            );
        }
        return program;
    }

    private void ensureActive(HealingPlan plan) {
        if (plan.getStatus() != HealingPlanStatus.ACTIVE) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "HEALING_PLAN_NOT_ACTIVE",
                "Payment verification is required before scheduling."
            );
        }
    }

    private void validateDates(LocalDate startsOn, LocalDate endsOn) {
        if (endsOn != null && endsOn.isBefore(startsOn)) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "INVALID_HEALING_PLAN_RANGE",
                "Healing plan end date cannot be before its start date."
            );
        }
    }

    private LocalDate parsePeriodMonth(String yearMonth) {
        try {
            return YearMonth.parse(yearMonth).atDay(1);
        } catch (RuntimeException exception) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "INVALID_HEALING_PLAN_MONTH",
                "Provide a valid year and month in YYYY-MM format."
            );
        }
    }

    private void validatePeriodMonth(HealingPlan plan, LocalDate periodMonth) {
        LocalDate currentMonth = OffsetDateTime.now(IndiaTime.ZONE)
            .toLocalDate()
            .withDayOfMonth(1);
        if (periodMonth.isBefore(currentMonth)) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "HEALING_PLAN_MONTH_IN_PAST",
                "Healing plan month must be current or future."
            );
        }
        if (periodMonth.isBefore(plan.getStartsOn().withDayOfMonth(1))) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "HEALING_PLAN_MONTH_BEFORE_START",
                "Healing plan month is before the plan start date."
            );
        }
        if (plan.getEndsOn() != null
            && periodMonth.isAfter(plan.getEndsOn().withDayOfMonth(1))) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "HEALING_PLAN_MONTH_AFTER_END",
                "Healing plan month is after the plan end date."
            );
        }
    }

    private String fingerprint(UUID sessionId, OffsetDateTime startAt) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(
                (sessionId + "|" + startAt).getBytes(StandardCharsets.UTF_8)
            );
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
