package com.auralife.api.service;

import com.auralife.api.dto.AdminAppointmentResponse;
import com.auralife.api.dto.AppointmentConfirmationResponse;
import com.auralife.api.dto.BookingStatusRequest;
import com.auralife.api.dto.BookingStatusResponse;
import com.auralife.api.dto.AppointmentStatusUpdateRequest;
import com.auralife.api.dto.GuestAppointmentRequest;
import com.auralife.api.dto.PageResponse;
import com.auralife.api.entity.Appointment;
import com.auralife.api.entity.AppointmentConsent;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.entity.AppointmentStatusHistory;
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
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class AppointmentService {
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
        this.privacyPolicyVersion = privacyPolicyVersion;
        this.wellnessPolicyVersion = wellnessPolicyVersion;
    }

    @Transactional
    public AppointmentConfirmationResponse requestGuestAppointment(
        GuestAppointmentRequest request,
        String idempotencyKey
    ) {
        UUID key;
        try {
            key = UUID.fromString(idempotencyKey);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY", "Idempotency-Key must be a UUID.");
        }
        String normalizedKey = key.toString();
        String fingerprint = fingerprint(request);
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

        validateTimezone(request.requestedStartAt(), request.timezone());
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
        Customer customer = customerRepository.save(new Customer(
            null,
            request.fullName().trim(),
            request.phoneE164(),
            email
        ));
        if (StringUtils.hasText(request.city()) || StringUtils.hasText(request.country())) {
            addressRepository.save(new CustomerAddress(
                customer,
                cleanOptional(request.city()),
                cleanOptional(request.country()),
                request.timezone(),
                true
            ));
        }
        Appointment appointment = appointmentRepository.saveAndFlush(new Appointment(
            customer,
            program,
            request.requestedStartAt(),
            request.timezone(),
            request.sessionType(),
            "GUEST",
            normalizedKey,
            fingerprint
        ));
        historyRepository.save(new AppointmentStatusHistory(
            appointment,
            null,
            AppointmentStatus.PENDING,
            null
        ));
        consentRepository.save(new AppointmentConsent(appointment, "PRIVACY", privacyPolicyVersion));
        consentRepository.save(new AppointmentConsent(appointment, "WELLNESS_DISCLAIMER", wellnessPolicyVersion));
        return AppointmentConfirmationResponse.from(appointment);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminAppointmentResponse> listAdminAppointments(int page, int size) {
        Page<Appointment> appointments = appointmentRepository.findAllByOrderByCreatedAtDesc(pageRequest(page, size));
        return PageResponse.from(appointments.map(AdminAppointmentResponse::from));
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminAppointmentResponse> listCustomerAppointments(UUID userId, int page, int size) {
        Page<Appointment> appointments = appointmentRepository.findByCustomerUserIdOrderByCreatedAtDesc(
            userId,
            pageRequest(page, size)
        );
        return PageResponse.from(appointments.map(AdminAppointmentResponse::from));
    }

    @Transactional(readOnly = true)
    public BookingStatusResponse getGuestBookingStatus(BookingStatusRequest request) {
        Appointment appointment = appointmentRepository.findByBookingReferenceAndCustomer_PhoneE164(
                request.bookingReference().trim().toUpperCase(),
                request.phoneE164().trim()
            )
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "BOOKING_NOT_FOUND",
                "No booking request matched the reference and phone number."
            ));
        return BookingStatusResponse.from(appointment);
    }

    @Transactional
    public AdminAppointmentResponse updateStatus(
        UUID appointmentId,
        AppointmentStatusUpdateRequest request,
        UUID actorId
    ) {
        Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "APPOINTMENT_NOT_FOUND", "Appointment was not found."));
        AppointmentStatus previousStatus = appointment.getStatus();
        ensureTransitionAllowed(previousStatus, request.status());
        UserAccount actor = userAccountRepository.findById(actorId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_ADMIN", "Administrator account was not found."));

        if (request.status() == AppointmentStatus.CONFIRMED || request.status() == AppointmentStatus.RESCHEDULED) {
            assignSchedule(appointment, request);
        } else if (request.healerId() != null || request.scheduledStartAt() != null) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "UNEXPECTED_SCHEDULE",
                "Healer and schedule are only accepted when confirming or rescheduling."
            );
        }

        appointment.setStatus(request.status());
        if (request.status() == AppointmentStatus.CONFIRMED || request.status() == AppointmentStatus.RESCHEDULED) {
            ensureTherapySession(appointment);
        } else if (request.status() == AppointmentStatus.CANCELLED || request.status() == AppointmentStatus.REJECTED) {
            therapySessionRepository.findByAppointmentId(appointment.getId())
                .ifPresent(session -> session.setStatus(TherapySessionStatus.CANCELLED));
        } else if (request.status() == AppointmentStatus.COMPLETED) {
            therapySessionRepository.findByAppointmentId(appointment.getId())
                .ifPresent(session -> session.setStatus(TherapySessionStatus.COMPLETED));
        }

        historyRepository.save(new AppointmentStatusHistory(appointment, previousStatus, request.status(), actor));
        return AdminAppointmentResponse.from(appointment);
    }

    private void assignSchedule(Appointment appointment, AppointmentStatusUpdateRequest request) {
        if (request.healerId() == null || request.scheduledStartAt() == null) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "SCHEDULE_REQUIRED",
                "An active healer and scheduled start time are required to confirm or reschedule."
            );
        }
        Short duration = appointment.getProgram().getSessionDurationMinutes();
        if (duration == null || duration < 1) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "PROGRAM_DURATION_NOT_CONFIGURED",
                "Configure a session duration for the program before scheduling it."
            );
        }
        OffsetDateTime startAt = request.scheduledStartAt();
        if (!startAt.isAfter(OffsetDateTime.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SCHEDULE_MUST_BE_FUTURE", "Scheduled time must be in the future.");
        }
        validateTimezone(startAt, appointment.getTimezone());

        Healer healer = healerRepository.findActiveByIdForUpdate(request.healerId())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACTIVE_HEALER_NOT_FOUND", "Active healer was not found."));
        OffsetDateTime endAt = startAt.plusMinutes(duration);
        if (!isWithinAvailability(healer.getId(), startAt, endAt)) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "HEALER_UNAVAILABLE",
                "The requested time is outside the healer's configured availability."
            );
        }
        if (appointmentRepository.hasScheduleConflict(
            healer.getId(),
            appointment.getId(),
            SCHEDULED_STATUSES,
            startAt,
            endAt
        )) {
            throw new ApiException(HttpStatus.CONFLICT, "HEALER_SCHEDULE_CONFLICT", "The healer already has an appointment at that time.");
        }

        appointment.setHealerId(healer.getId());
        appointment.setScheduledStartAt(startAt);
        appointment.setScheduledEndAt(endAt);
    }

    private boolean isWithinAvailability(UUID healerId, OffsetDateTime startAt, OffsetDateTime endAt) {
        List<HealerAvailabilityException> exceptions = availabilityExceptionRepository.findByHealerId(healerId);
        if (exceptions.stream().anyMatch(exception ->
            !exception.isAvailable()
                && exception.getStartsAt().isBefore(endAt)
                && exception.getEndsAt().isAfter(startAt)
        )) {
            return false;
        }
        if (exceptions.stream().anyMatch(exception ->
            exception.isAvailable()
                && !startAt.isBefore(exception.getStartsAt())
                && !endAt.isAfter(exception.getEndsAt())
        )) {
            return true;
        }

        for (HealerAvailability availability : availabilityRepository.findByHealerIdAndActiveTrue(healerId)) {
            ZoneId zone = zoneId(availability.getTimezone());
            ZonedDateTime localStart = startAt.atZoneSameInstant(zone);
            ZonedDateTime localEnd = endAt.atZoneSameInstant(zone);
            LocalDate localDate = localStart.toLocalDate();
            boolean effective = (availability.getEffectiveFrom() == null || !localDate.isBefore(availability.getEffectiveFrom()))
                && (availability.getEffectiveTo() == null || !localDate.isAfter(availability.getEffectiveTo()));
            short weekday = (short) (localStart.getDayOfWeek().getValue() % 7);
            if (effective
                && availability.getWeekday() == weekday
                && localStart.toLocalDate().equals(localEnd.toLocalDate())
                && !localStart.toLocalTime().isBefore(availability.getStartTime())
                && !localEnd.toLocalTime().isAfter(availability.getEndTime())) {
                return true;
            }
        }
        return false;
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

    private void validateTimezone(OffsetDateTime dateTime, String timezone) {
        ZoneId zone = zoneId(timezone);
        if (!zone.getRules().getOffset(dateTime.toInstant()).equals(dateTime.getOffset())) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "TIMEZONE_OFFSET_MISMATCH",
                "The selected time offset does not match the provided timezone."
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
