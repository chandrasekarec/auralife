package com.auralife.api.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.jdbc.core.JdbcTemplate;

import com.auralife.api.dto.AdminAppointmentResponse;
import com.auralife.api.dto.AppointmentConfirmationResponse;
import com.auralife.api.dto.AppointmentStatusUpdateRequest;
import com.auralife.api.dto.BookingStatusRequest;
import com.auralife.api.dto.BookingStatusResponse;
import com.auralife.api.dto.CampBookingRequest;
import com.auralife.api.dto.GuestAppointmentRequest;
import com.auralife.api.dto.PageResponse;
import com.auralife.api.entity.Appointment;
import com.auralife.api.entity.AppointmentConsent;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.entity.AppointmentStatusHistory;
import com.auralife.api.entity.BookingType;
import com.auralife.api.entity.Customer;
import com.auralife.api.entity.CustomerAddress;
import com.auralife.api.entity.Healer;
import com.auralife.api.entity.HealerAvailability;
import com.auralife.api.entity.HealerAvailabilityException;
import com.auralife.api.entity.Program;
import com.auralife.api.entity.SessionType;
import com.auralife.api.entity.TherapySession;
import com.auralife.api.entity.TherapySessionStatus;
import com.auralife.api.entity.UserAccount;
import com.auralife.api.exception.ApiException;
import com.auralife.api.phone.PhoneNumberSupport;
import com.auralife.api.repository.AppointmentConsentRepository;
import com.auralife.api.repository.AppointmentRepository;
import com.auralife.api.repository.AppointmentStatusHistoryRepository;
import com.auralife.api.repository.CustomerAddressRepository;
import com.auralife.api.repository.CustomerRepository;
import com.auralife.api.repository.HealerAvailabilityExceptionRepository;
import com.auralife.api.repository.HealerAvailabilityRepository;
import com.auralife.api.repository.HealerRepository;
import com.auralife.api.repository.ProgramRepository;
import com.auralife.api.repository.TherapySessionRepository;
import com.auralife.api.repository.UserAccountRepository;
import com.auralife.api.repository.WellnessCategoryRepository;
import com.auralife.api.repository.WellnessSubcategoryRepository;
import com.auralife.api.repository.WellnessProgramRepository;
import com.auralife.api.time.IndiaTime;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class AppointmentService {
    private static final Logger log = LoggerFactory.getLogger(AppointmentService.class);
    private static final List<AppointmentStatus> SCHEDULED_STATUSES = List.of(
        AppointmentStatus.CONFIRMED,
        AppointmentStatus.RESCHEDULED
    );
    private static final int MAX_PAGE_SIZE = 100;

    private final AppointmentRepository appointmentRepository;
    private final AppointmentStatusHistoryRepository historyRepository;
    private final AppointmentConsentRepository consentRepository;
    private final CustomerRepository customerRepository;
    private final CustomerAddressRepository addressRepository;
    private final ProgramRepository programRepository;
    private final HealerRepository healerRepository;
    private final HealerAvailabilityRepository availabilityRepository;
    private final HealerAvailabilityExceptionRepository availabilityExceptionRepository;
    private final TherapySessionRepository therapySessionRepository;
    private final UserAccountRepository userAccountRepository;
    private final ObjectMapper objectMapper;
    private final NotificationService notificationService;
    private final BookingAvailabilityService availabilityService;
    private final WellnessCategoryRepository wellnessCategoryRepository;
    private final WellnessSubcategoryRepository wellnessSubcategoryRepository;
    private final WellnessProgramRepository wellnessProgramRepository;
    private final JdbcTemplate jdbcTemplate;
    private final String privacyPolicyVersion;
    private final String wellnessPolicyVersion;

    public AppointmentService(
        AppointmentRepository appointmentRepository,
        AppointmentStatusHistoryRepository historyRepository,
        AppointmentConsentRepository consentRepository,
        CustomerRepository customerRepository,
        CustomerAddressRepository addressRepository,
        ProgramRepository programRepository,
        HealerRepository healerRepository,
        HealerAvailabilityRepository availabilityRepository,
        HealerAvailabilityExceptionRepository availabilityExceptionRepository,
        TherapySessionRepository therapySessionRepository,
        UserAccountRepository userAccountRepository,
        ObjectMapper objectMapper,
        NotificationService notificationService,
        BookingAvailabilityService availabilityService,
        WellnessCategoryRepository wellnessCategoryRepository,
        WellnessSubcategoryRepository wellnessSubcategoryRepository,
        WellnessProgramRepository wellnessProgramRepository,
        JdbcTemplate jdbcTemplate,
        @Value("${app.policies.privacy-version:}") String privacyPolicyVersion,
        @Value("${app.policies.wellness-version:}") String wellnessPolicyVersion
    ) {
        this.appointmentRepository = appointmentRepository;
        this.historyRepository = historyRepository;
        this.consentRepository = consentRepository;
        this.customerRepository = customerRepository;
        this.addressRepository = addressRepository;
        this.programRepository = programRepository;
        this.healerRepository = healerRepository;
        this.availabilityRepository = availabilityRepository;
        this.availabilityExceptionRepository = availabilityExceptionRepository;
        this.therapySessionRepository = therapySessionRepository;
        this.userAccountRepository = userAccountRepository;
        this.objectMapper = objectMapper;
        this.notificationService = notificationService;
        this.availabilityService = availabilityService;
        this.wellnessCategoryRepository = wellnessCategoryRepository;
        this.wellnessSubcategoryRepository = wellnessSubcategoryRepository;
        this.wellnessProgramRepository = wellnessProgramRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.privacyPolicyVersion = privacyPolicyVersion;
        this.wellnessPolicyVersion = wellnessPolicyVersion;
    }

    @Transactional
    public AppointmentConfirmationResponse requestGuestAppointment(
        GuestAppointmentRequest request,
        String idempotencyKey
    ) {
        return requestAppointment(request, idempotencyKey, null, false, null, null);
    }

    @Transactional
    public AppointmentConfirmationResponse requestCustomerAppointment(
        GuestAppointmentRequest request,
        String idempotencyKey,
        UUID userId
    ) {
        return requestAppointment(request, idempotencyKey, userId, true, null, null);
    }

    @Transactional
    public AppointmentConfirmationResponse requestCampAppointment(
        CampBookingRequest request,
        String idempotencyKey,
        UUID userId,
        LocalTime startTime
    ) {
        OffsetDateTime requestedStartAt = request.campDate()
            .atTime(startTime)
            .atZone(IndiaTime.ZONE)
            .toOffsetDateTime();
        GuestAppointmentRequest appointmentRequest = new GuestAppointmentRequest(
            request.fullName(),
            request.phoneE164(),
            request.email(),
            request.city(),
            request.country(),
            "free-sample",
            requestedStartAt,
            IndiaTime.ZONE_ID,
            SessionType.IN_PERSON,
            request.privacyConsentAccepted(),
            request.wellnessDisclaimerAccepted(),
            request.emailNotificationsConsentAccepted(),
            request.whatsappNotificationsConsentAccepted(),
            null
        );
        return requestAppointment(
            appointmentRequest,
            idempotencyKey,
            userId,
            false,
            BookingType.THURSDAY_CAMP,
            request.campDate()
        );
    }

    private AppointmentConfirmationResponse requestAppointment(
        GuestAppointmentRequest request,
        String idempotencyKey,
        UUID userId,
        boolean requireAvailability,
        BookingType forcedBookingType,
        LocalDate campDate
    ) {
        String normalizedPhoneE164 = PhoneNumberSupport.normalizeE164(request.phoneE164());
        validateWellnessSelection(request);
        if (request.sessionType() == SessionType.DISTANCE
            && !StringUtils.hasText(request.clientPhotoUrl())) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "DISTANCE_PHOTO_REQUIRED",
                "A client photo is required for Distance Healing."
            );
        }
        if (request.sessionType() == SessionType.DISTANCE
            && request.clientPhotoUrl().length() > 5 * 1024 * 1024) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "DISTANCE_PHOTO_TOO_LARGE",
                "The client photo is too large."
            );
        }
        UUID key;
        try {
            key = UUID.fromString(idempotencyKey);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY", "Idempotency-Key must be a UUID.");
        }
        String normalizedKey = key.toString();
        String fingerprint = fingerprint(normalizedPhoneRequest(request));
        var existing = appointmentRepository.findByIdempotencyKeyForUpdate(normalizedKey);
        if (existing.isPresent()) {
            Appointment appointment = existing.get();
            if (!MessageDigest.isEqual(
                appointment.getRequestFingerprint().getBytes(StandardCharsets.US_ASCII),
                fingerprint.getBytes(StandardCharsets.US_ASCII)
            )) {
                throw new ApiException(
                    HttpStatus.CONFLICT,
                    "IDEMPOTENCY_KEY_REUSED",
                    "This idempotency key was already used for a different request."
                );
            }
            return AppointmentConfirmationResponse.from(appointment);
        }
        if (!StringUtils.hasText(privacyPolicyVersion) || !StringUtils.hasText(wellnessPolicyVersion)) {
            throw new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "CONSENT_POLICY_NOT_CONFIGURED",
                "Privacy and wellness policy versions must be configured before accepting booking requests."
            );
        }

        validateIndiaTimezone(request.timezone(), request.requestedStartAt());
        Program program = programRepository.findBySlugAndActiveTrueAndPublishedTrue(request.programSlug())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PROGRAM_NOT_FOUND", "Published program was not found."));
        if (!program.getSessionTypes().contains(request.sessionType())) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "SESSION_TYPE_UNAVAILABLE",
                "The selected session type is not available for this program."
            );
        }

        String email = StringUtils.hasText(request.email()) ? request.email().trim() : null;
        Customer customer = userId == null
            ? customerRepository.findByPhoneE164ForUpdate(normalizedPhoneE164)
                .orElseGet(() -> customerRepository.save(new Customer(
                    null,
                    request.fullName().trim(),
                    normalizedPhoneE164,
                    email
                )))
            : customerRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ApiException(
                    HttpStatus.NOT_FOUND,
                    "CUSTOMER_NOT_FOUND",
                    "Customer account was not found."
                ));

        if (campDate != null && appointmentRepository.countCustomerCampBookingsOnDate(
            customer.getId(),
            campDate,
            List.of(AppointmentStatus.REJECTED, AppointmentStatus.CANCELLED)
        ) > 0) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "CAMP_BOOKING_EXISTS",
                "A free Thursday Healing Camp booking already exists for this customer and camp date."
            );
        }

        OffsetDateTime requestedStartAt = IndiaTime.normalize(request.requestedStartAt());
        resolveBookingHealer(request, requestedStartAt, requireAvailability);
        BookingType bookingType = forcedBookingType != null
            ? forcedBookingType
            : customer.getFreeSampleUsedAt() == null
                ? BookingType.FREE_SAMPLE
                : BookingType.PAID;
        if (forcedBookingType == null && bookingType == BookingType.FREE_SAMPLE) {
            customer.setFreeSampleUsedAt(OffsetDateTime.now(IndiaTime.ZONE));
            customerRepository.save(customer);
        }
        if (StringUtils.hasText(request.city()) || StringUtils.hasText(request.country())) {
            addressRepository.save(new CustomerAddress(
                customer,
                cleanOptional(request.city()),
                cleanOptional(request.country()),
                IndiaTime.ZONE_ID,
                true
            ));
        }
        Appointment appointment = new Appointment(
            customer,
            program,
            requestedStartAt,
            IndiaTime.ZONE_ID,
            request.sessionType(),
            userId == null ? "GUEST" : "CUSTOMER_ACCOUNT",
            normalizedKey,
            fingerprint,
            bookingType,
            campDate
        );
        appointment.setDistanceHealingDetails(
            cleanOptional(request.healingPurpose()),
            cleanOptional(request.preferredTimeSlot()),
            cleanOptional(request.clientPhotoUrl())
        );
        appointment.setWellnessSelection(
            request.wellnessCategoryId(),
            request.wellnessSubcategoryId(),
            request.wellnessProgramId()
        );
        appointment = appointmentRepository.saveAndFlush(appointment);
        historyRepository.save(new AppointmentStatusHistory(
            appointment,
            null,
            AppointmentStatus.PENDING,
            null
        ));
        consentRepository.save(new AppointmentConsent(appointment, "PRIVACY", privacyPolicyVersion));
        consentRepository.save(new AppointmentConsent(appointment, "WELLNESS_DISCLAIMER", wellnessPolicyVersion));
        if (Boolean.TRUE.equals(request.emailNotificationsConsentAccepted())) {
            consentRepository.save(new AppointmentConsent(
                appointment, "EMAIL_NOTIFICATIONS", privacyPolicyVersion));
        }
        if (Boolean.TRUE.equals(request.whatsappNotificationsConsentAccepted())) {
            consentRepository.save(new AppointmentConsent(
                appointment, "WHATSAPP_NOTIFICATIONS", privacyPolicyVersion));
        }
        try {
            notificationService.enqueueAppointmentEvent(appointment, "BOOKING_RECEIVED");
        } catch (RuntimeException exception) {
            log.error("Could not queue notifications for booking {}", appointment.getBookingReference(), exception);
        }
        return AppointmentConfirmationResponse.from(appointment);
    }

    private UUID resolveBookingHealer(
        GuestAppointmentRequest request,
        OffsetDateTime requestedStartAt,
        boolean requireAvailability
    ) {
        UUID healerId = request.healerId();
        if (healerId != null) {
            if (!availabilityService.validateBookingSlot(healerId, requestedStartAt)) {
                throw new ApiException(
                    HttpStatus.CONFLICT,
                    "SLOT_UNAVAILABLE",
                    "The selected date and time are no longer available."
                );
            }
            return healerId;
        }

        UUID resolved = availabilityService.resolveHealerForSlot(requestedStartAt);
        if (resolved != null) return resolved;
        if (requireAvailability || availabilityService.hasAvailabilityForDate(
            requestedStartAt.atZoneSameInstant(IndiaTime.ZONE).toLocalDate()
        )) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "SLOT_UNAVAILABLE",
                "The selected date and time are no longer available."
            );
        }
        return null;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminAppointmentResponse> listAdminAppointments(int page, int size) {
        log.info("Listing admin appointments: page={}, size={}", page, size);
        PageRequest pageRequest = pageRequest(page, size);
        log.info("Built page request for admin appointments: page={}, size={}", pageRequest.getPageNumber(), pageRequest.getPageSize());
        Page<Appointment> appointments = appointmentRepository.findAllByOrderByCreatedAtDesc(pageRequest);
        log.info("Loaded {} admin appointments for page {}", appointments.getNumberOfElements(), page);
        PageResponse<AdminAppointmentResponse> response = PageResponse.from(appointments.map(AdminAppointmentResponse::from));
        log.info("Built admin appointment page response");
        return response;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminAppointmentResponse> listCustomerAppointments(UUID userId, int page, int size) {
        log.info("Listing appointments for customer user {}: page={}, size={}", userId, page, size);
        PageRequest pageRequest = pageRequest(page, size);
        log.info("Built page request for customer {}: page={}, size={}", userId, pageRequest.getPageNumber(), pageRequest.getPageSize());
        Page<Appointment> appointments = appointmentRepository.findByCustomerUserIdOrderByCreatedAtDesc(
            userId,
            pageRequest
        );
        log.info("Loaded {} appointments for customer {} on page {}", appointments.getNumberOfElements(), userId, page);
        PageResponse<AdminAppointmentResponse> response = PageResponse.from(appointments.map(AdminAppointmentResponse::from));
        log.info("Built customer appointment page response");
        return response;
    }

    @Transactional(readOnly = true)
    public BookingStatusResponse getGuestBookingStatus(BookingStatusRequest request) {
        log.info("Looking up guest booking status for reference {}", request.bookingReference());
        String phoneE164 = PhoneNumberSupport.normalizeE164(request.phoneE164());
        Appointment appointment = appointmentRepository.findByBookingReferenceAndCustomer_PhoneE164(
                request.bookingReference().trim().toUpperCase(),
                phoneE164
            )
            .orElseThrow(() -> {
                log.warn("Guest booking not found for reference {}", request.bookingReference());
                return new ApiException(
                    HttpStatus.NOT_FOUND,
                    "BOOKING_NOT_FOUND",
                    "No booking request matched the reference and phone number."
                );
            });
        log.info("Found guest booking {} with status {}", appointment.getBookingReference(), appointment.getStatus());
        BookingStatusResponse response = BookingStatusResponse.from(appointment);
        log.info("Built guest booking status response");
        return response;
    }

    @Transactional
    public AdminAppointmentResponse reassignHealer(
        UUID appointmentId,
        com.auralife.api.dto.HealerReassignmentRequest request,
        UUID actorId
    ) {
        Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "APPOINTMENT_NOT_FOUND",
                "Appointment was not found."
            ));
        Healer healer = healerRepository.findActiveByIdForUpdate(request.healerId())
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "ACTIVE_HEALER_NOT_FOUND",
                "Active healer was not found."
            ));
        if (appointment.getScheduledStartAt() == null || appointment.getScheduledEndAt() == null) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "APPOINTMENT_NOT_SCHEDULED",
                "Only scheduled appointments can be reassigned."
            );
        }
        if (appointmentRepository.hasScheduleConflict(
            healer.getId(),
            appointmentId,
            SCHEDULED_STATUSES,
            appointment.getScheduledStartAt(),
            appointment.getScheduledEndAt()
        )) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "HEALER_SCHEDULE_CONFLICT",
                "The selected healer already has an overlapping appointment."
            );
        }
        UUID previousHealerId = appointment.getHealerId();
        appointment.setHealerId(healer.getId());
        appointmentRepository.save(appointment);
        jdbcTemplate.update("""
            UPDATE auralife.appointments
            SET reassigned_at = now(), reassigned_by = ?, reassignment_reason = ?
            WHERE id = ?
            """, actorId, request.reason().trim(), appointmentId);
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs
              (actor_user_id, action, resource_type, resource_id, metadata)
            VALUES (?, 'APPOINTMENT_HEALER_REASSIGNED', 'APPOINTMENT', ?,
              jsonb_build_object('previousHealerId', ?, 'newHealerId', ?, 'reason', ?))
            """, actorId, appointmentId,
            previousHealerId == null ? null : previousHealerId.toString(),
            healer.getId().toString(),
            request.reason().trim()
        );
        return AdminAppointmentResponse.from(appointment);
    }

    @Transactional
    public AdminAppointmentResponse updateStatus(
        UUID appointmentId,
        AppointmentStatusUpdateRequest request,
        UUID actorId
    ) {
        log.info("Updating appointment status: appointmentId={}, actorId={}, requestedStatus={}",
            appointmentId, actorId, request.status());
        Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "APPOINTMENT_NOT_FOUND", "Appointment was not found."));
        log.info("Loaded appointment {} for status update", appointmentId);
        AppointmentStatus previousStatus = appointment.getStatus();
        log.info("Appointment {} current status is {}", appointmentId, previousStatus);
        ensureTransitionAllowed(previousStatus, request.status());
        log.info("Validated status transition for appointment {}: {} -> {}", appointmentId, previousStatus, request.status());
        UserAccount actor = userAccountRepository.findById(actorId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_ADMIN", "Administrator account was not found."));
        log.info("Validated actor {} for appointment status update", actorId);

        if (request.status() == AppointmentStatus.CONFIRMED || request.status() == AppointmentStatus.RESCHEDULED) {
            log.info("Assigning schedule for appointment {} with status {}", appointmentId, request.status());
            assignSchedule(appointment, request);
            log.info("Assigned schedule for appointment {}", appointmentId);
        } else if (request.healerId() != null || request.scheduledStartAt() != null) {
            log.warn("Unexpected schedule supplied for appointment {} with status {}", appointmentId, request.status());
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "UNEXPECTED_SCHEDULE",
                "Healer and schedule are only accepted when confirming or rescheduling."
            );
        } else {
            log.info("No schedule supplied for appointment {} status {}", appointmentId, request.status());
        }

        appointment.setStatus(request.status());
        log.info("Set appointment {} status to {}", appointmentId, request.status());
        if (request.status() == AppointmentStatus.CONFIRMED || request.status() == AppointmentStatus.RESCHEDULED) {
            ensureTherapySession(appointment);
            log.info("Ensured therapy session exists for appointment {}", appointmentId);
        } else if (request.status() == AppointmentStatus.CANCELLED || request.status() == AppointmentStatus.REJECTED) {
            therapySessionRepository.findByAppointmentId(appointment.getId())
                .ifPresent(session -> {
                    session.setStatus(TherapySessionStatus.CANCELLED);
                    log.info("Cancelled therapy session {} for appointment {}", session.getId(), appointmentId);
                });
        } else if (request.status() == AppointmentStatus.COMPLETED) {
            therapySessionRepository.findByAppointmentId(appointment.getId())
                .ifPresent(session -> {
                    session.setStatus(TherapySessionStatus.COMPLETED);
                    log.info("Completed therapy session {} for appointment {}", session.getId(), appointmentId);
                });
        }

        historyRepository.save(new AppointmentStatusHistory(appointment, previousStatus, request.status(), actor));
        log.info("Saved status history for appointment {}: {} -> {}", appointmentId, previousStatus, request.status());
        String notificationEvent = switch (request.status()) {
            case CONFIRMED -> "CONFIRMATION";
            case RESCHEDULED -> "RESCHEDULED";
            case CANCELLED -> "CANCELLATION";
            default -> null;
        };
        log.info("Selected notification event {} for appointment {}", notificationEvent, appointmentId);
        if (notificationEvent != null) {
            try {
                notificationService.enqueueAppointmentEvent(appointment, notificationEvent);
                log.info("Queued {} notification for appointment {}", notificationEvent, appointmentId);
            } catch (RuntimeException exception) {
                log.error("Could not queue {} notification for booking {}",
                    notificationEvent, appointment.getBookingReference(), exception);
            }
        } else {
            log.info("No notification queued for appointment {} status {}", appointmentId, request.status());
        }
        log.info("Completed status update for appointment {}", appointmentId);
        return AdminAppointmentResponse.from(appointment);
    }

    private void assignSchedule(Appointment appointment, AppointmentStatusUpdateRequest request) {
        log.info("Starting schedule assignment for appointment {}", appointment.getId());
        if (request.healerId() == null || request.scheduledStartAt() == null) {
            log.warn("Schedule assignment missing healer or start time for appointment {}", appointment.getId());
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "SCHEDULE_REQUIRED",
                "An active healer and scheduled start time are required to confirm or reschedule."
            );
        }
        log.info("Schedule assignment has healer {} and start time {} for appointment {}",
            request.healerId(), request.scheduledStartAt(), appointment.getId());
        Short duration = appointment.getProgram().getSessionDurationMinutes();
        log.info("Resolved session duration {} for appointment {}", duration, appointment.getId());
        if (duration == null || duration < 1) {
            log.warn("Session duration is not configured for appointment {}", appointment.getId());
            throw new ApiException(
                HttpStatus.CONFLICT,
                "PROGRAM_DURATION_NOT_CONFIGURED",
                "Configure a session duration for the program before scheduling it."
            );
        }
        validateIndiaTimestamp(request.scheduledStartAt());
        log.info("Validated India timestamp {} for appointment {}", request.scheduledStartAt(), appointment.getId());
        OffsetDateTime startAt = IndiaTime.normalize(request.scheduledStartAt());
        log.info("Normalized scheduled start time to {} for appointment {}", startAt, appointment.getId());
        if (!startAt.isAfter(OffsetDateTime.now(IndiaTime.ZONE))) {
            log.warn("Scheduled start time {} is not in the future for appointment {}", startAt, appointment.getId());
            throw new ApiException(HttpStatus.BAD_REQUEST, "SCHEDULE_MUST_BE_FUTURE", "Scheduled time must be in the future.");
        }
        log.info("Verified scheduled start time is in the future for appointment {}", appointment.getId());
        validateTimezone(appointment.getTimezone());
        log.info("Validated timezone {} for appointment {}", appointment.getTimezone(), appointment.getId());

        Healer healer = healerRepository.findActiveByIdForUpdate(request.healerId())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACTIVE_HEALER_NOT_FOUND", "Active healer was not found."));
        log.info("Found active healer {} for appointment {}", healer.getId(), appointment.getId());
        OffsetDateTime endAt = startAt.plusMinutes(duration);
        log.info("Calculated scheduled interval {}..{} for appointment {}", startAt, endAt, appointment.getId());
        if (!isWithinAvailability(healer.getId(), startAt, endAt)) {
            log.warn("Healer {} is unavailable for scheduled interval {}..{} on appointment {}",
                healer.getId(), startAt, endAt, appointment.getId());
            throw new ApiException(
                HttpStatus.CONFLICT,
                "HEALER_UNAVAILABLE",
                "The requested time is outside the healer's configured availability."
            );
        }
        log.info("Healer {} availability passed for appointment {}", healer.getId(), appointment.getId());
        boolean hasScheduleConflict = appointmentRepository.hasScheduleConflict(
            healer.getId(),
            appointment.getId(),
            SCHEDULED_STATUSES,
            startAt,
            endAt
        );
        log.info("Checked schedule conflicts for healer {} and appointment {}: {}",
            healer.getId(), appointment.getId(), hasScheduleConflict);
        if (hasScheduleConflict) {
            log.warn("Schedule conflict found for healer {} and appointment {}", healer.getId(), appointment.getId());
            throw new ApiException(HttpStatus.CONFLICT, "HEALER_SCHEDULE_CONFLICT", "The healer already has an appointment at that time.");
        }

        appointment.setHealerId(healer.getId());
        log.info("Assigned healer {} to appointment {}", healer.getId(), appointment.getId());
        appointment.setScheduledStartAt(startAt);
        log.info("Assigned scheduled start time {} to appointment {}", startAt, appointment.getId());
        appointment.setScheduledEndAt(endAt);
        log.info("Assigned scheduled end time {} to appointment {}", endAt, appointment.getId());
        log.info("Completed schedule assignment for appointment {}", appointment.getId());
    }

    private boolean isWithinAvailability(UUID healerId, OffsetDateTime startAt, OffsetDateTime endAt) {
        log.info("Checking availability for healer {} in interval {}..{}", healerId, startAt, endAt);
        List<HealerAvailabilityException> exceptions = availabilityExceptionRepository.findByHealerId(healerId);
        log.info("Found {} availability exceptions for healer {}", exceptions.size(), healerId);
        HealerAvailabilityException blockingException = exceptions.stream().filter(exception ->
            !exception.isAvailable()
                && exception.getStartsAt().isBefore(endAt)
                && exception.getEndsAt().isAfter(startAt)
        ).findFirst().orElse(null);
        log.info("Blocking availability exception for healer {}: {}", healerId, blockingException);
        if (blockingException != null) {
            log.warn(
                "Healer {} blocked by availability exception {}..{} for requested interval {}..{}",
                healerId,
                blockingException.getStartsAt(),
                blockingException.getEndsAt(),
                startAt,
                endAt
            );
            return false;
        }

        boolean matchesAvailabilityException = exceptions.stream().anyMatch(exception ->
            exception.isAvailable()
                && !startAt.isBefore(exception.getStartsAt())
                && !endAt.isAfter(exception.getEndsAt())
        );
        log.info("Availability exception override matched for healer {}: {}", healerId, matchesAvailabilityException);
        if (matchesAvailabilityException) {
            log.info("Healer {} availability confirmed by availability exception", healerId);
            return true;
        }

        List<HealerAvailability> availabilities = availabilityRepository.findByHealerIdAndActiveTrue(healerId);
        log.info("Found {} active availability windows for healer {}", availabilities.size(), healerId);
        List<String> availabilityDetails = new ArrayList<>();
        for (HealerAvailability availability : availabilities) {
            ZonedDateTime localStart = startAt.atZoneSameInstant(IndiaTime.ZONE);
            ZonedDateTime localEnd = endAt.atZoneSameInstant(IndiaTime.ZONE);
            LocalDate localDate = localStart.toLocalDate();
            boolean effective = (availability.getEffectiveFrom() == null || !localDate.isBefore(availability.getEffectiveFrom()))
                && (availability.getEffectiveTo() == null || !localDate.isAfter(availability.getEffectiveTo()));
            short weekday = (short) (localStart.getDayOfWeek().getValue() % 7);
            boolean weekdayMatches = availability.getWeekday() == weekday;
            boolean sameLocalDay = localStart.toLocalDate().equals(localEnd.toLocalDate());
            boolean withinTimes = !localStart.toLocalTime().isBefore(availability.getStartTime())
                && !localEnd.toLocalTime().isAfter(availability.getEndTime());
            boolean matches = effective && weekdayMatches && sameLocalDay && withinTimes;
            log.info("Availability window {} overall match: {}", availability.getId(), matches);
            availabilityDetails.add(
                "weekday=" + availability.getWeekday()
                    + ", timezone=" + availability.getTimezone()
                    + ", window=" + availability.getStartTime() + "-" + availability.getEndTime()
                    + ", effective=" + effective
                    + ", weekdayMatches=" + weekdayMatches
                    + ", sameLocalDay=" + sameLocalDay
                    + ", withinTimes=" + withinTimes
            );
            if (matches) {
                log.info("Healer {} availability confirmed by window {}", healerId, availability.getId());
                return true;
            }
        }
        log.warn(
            "No availability match for healer {} in {}..{}; checked {} active windows: {}",
            healerId,
            startAt,
            endAt,
            availabilities.size(),
            availabilityDetails
        );
        return false;
    }

    @Transactional
    public void validateScheduleSlot(
        UUID healerId,
        OffsetDateTime startAt,
        OffsetDateTime endAt,
        UUID excludedAppointmentId
    ) {
        healerRepository.findActiveByIdForUpdate(healerId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "ACTIVE_HEALER_NOT_FOUND",
                "Active healer was not found."
            ));
        if (!isWithinAvailability(healerId, startAt, endAt)) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "HEALER_UNAVAILABLE",
                "The requested time is outside the healer's configured availability."
            );
        }
        if (appointmentRepository.hasScheduleConflict(
            healerId,
            excludedAppointmentId,
            SCHEDULED_STATUSES,
            startAt,
            endAt
        )) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "HEALER_SCHEDULE_CONFLICT",
                "The healer already has an appointment at that time."
            );
        }
    }

    private void ensureTherapySession(Appointment appointment) {
        therapySessionRepository.findByAppointmentId(appointment.getId()).orElseGet(() ->
            therapySessionRepository.save(new TherapySession(appointment, appointment.getProgram().getSessionDurationMinutes()))
        );
    }

    private void ensureTransitionAllowed(AppointmentStatus current, AppointmentStatus requested) {
        boolean allowed = switch (current) {
            case PENDING -> requested == AppointmentStatus.CONFIRMED
                || requested == AppointmentStatus.REJECTED
                || requested == AppointmentStatus.CANCELLED;
            case CONFIRMED -> requested == AppointmentStatus.RESCHEDULED
                || requested == AppointmentStatus.COMPLETED
                || requested == AppointmentStatus.CANCELLED;
            case RESCHEDULED -> requested == AppointmentStatus.RESCHEDULED
                || requested == AppointmentStatus.COMPLETED
                || requested == AppointmentStatus.CANCELLED;
            case COMPLETED, CANCELLED, REJECTED -> false;
        };
        if (!allowed) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "INVALID_APPOINTMENT_TRANSITION",
                "The appointment cannot transition from " + current + " to " + requested + "."
            );
        }
    }

    private void validateTimezone(String timezone) {
        zoneId(timezone);
    }

    private void validateIndiaTimezone(String timezone, OffsetDateTime value) {
        if (!IndiaTime.ZONE_ID.equals(timezone)) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "UNSUPPORTED_TIMEZONE",
                "All appointment times must use Asia/Kolkata (IST)."
            );
        }
        validateIndiaTimestamp(value);
    }

    private void validateIndiaTimestamp(OffsetDateTime value) {
        if (!IndiaTime.OFFSET.equals(value.getOffset())) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "UNSUPPORTED_TIMEZONE",
                "Appointment timestamps must include the IST offset +05:30."
            );
        }
    }

    private ZoneId zoneId(String timezone) {
        try {
            return ZoneId.of(timezone);
        } catch (DateTimeException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TIMEZONE", "Provide a valid IANA timezone.");
        }
    }

    private PageRequest pageRequest(int page, int size) {
        if (page < 0 || size < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Page must be non-negative and size must be positive.");
        }
        return PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE));
    }

    private String cleanOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private void validateWellnessSelection(GuestAppointmentRequest request) {
        // Legacy and non-wellness bookings may omit the taxonomy entirely.
        if (request.wellnessCategoryId() == null
            && request.wellnessSubcategoryId() == null
            && request.wellnessProgramId() == null) {
            return;
        }
        if (request.wellnessCategoryId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WELLNESS_CATEGORY_REQUIRED",
                "A wellness category is required.");
        }
        com.auralife.api.entity.WellnessCategory category = wellnessCategoryRepository.findById(request.wellnessCategoryId())
            .filter(com.auralife.api.entity.WellnessCategory::isActive)
            .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "WELLNESS_CATEGORY_UNAVAILABLE",
                "The selected wellness category is inactive or unavailable."));
        if (request.wellnessSubcategoryId() != null) {
            com.auralife.api.entity.WellnessSubcategory subcategory = wellnessSubcategoryRepository.findById(request.wellnessSubcategoryId())
                .filter(com.auralife.api.entity.WellnessSubcategory::isActive)
                .filter(value -> value.getCategory().getId().equals(category.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "WELLNESS_SUBCATEGORY_UNAVAILABLE",
                    "The selected subcategory is inactive or does not belong to the category."));
            if (request.wellnessProgramId() != null) {
                wellnessProgramRepository.findById(request.wellnessProgramId())
                    .filter(com.auralife.api.entity.WellnessProgram::isActive)
                    .filter(value -> value.getSubcategory().getId().equals(subcategory.getId()))
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "WELLNESS_PROGRAM_UNAVAILABLE",
                        "The selected wellness program is inactive or does not belong to the subcategory."));
            }
        } else if (request.wellnessProgramId() != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WELLNESS_SUBCATEGORY_REQUIRED",
                "A subcategory is required when a wellness program is selected.");
        }
    }

    private GuestAppointmentRequest normalizedPhoneRequest(GuestAppointmentRequest request) {
        return new GuestAppointmentRequest(
            request.fullName(),
            PhoneNumberSupport.normalizeE164(request.phoneE164()),
            request.email(),
            request.city(),
            request.country(),
            request.programSlug(),
            request.requestedStartAt(),
            request.timezone(),
            request.sessionType(),
            request.privacyConsentAccepted(),
            request.wellnessDisclaimerAccepted(),
            request.emailNotificationsConsentAccepted(),
            request.whatsappNotificationsConsentAccepted(),
            request.healerId(),
            request.healingPurpose(),
            request.preferredTimeSlot(),
            request.clientPhotoUrl(),
            request.wellnessCategoryId(),
            request.wellnessSubcategoryId(),
            request.wellnessProgramId()
        );
    }

    private String fingerprint(GuestAppointmentRequest request) {
        try {
            byte[] canonicalRequest = objectMapper.writeValueAsBytes(request);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonicalRequest));
        } catch (JacksonException exception) {
            throw new IllegalStateException("The appointment request could not be serialized for idempotency.", exception);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by this runtime.", exception);
        }
    }
}
