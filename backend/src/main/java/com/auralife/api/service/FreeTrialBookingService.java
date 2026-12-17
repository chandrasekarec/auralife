package com.auralife.api.service;

import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.AppointmentRepository;
import com.auralife.api.time.IndiaTime;
import com.auralife.api.dto.AvailableDateResponse;
import java.util.List;

@Service
public class FreeTrialBookingService {
    private final JdbcTemplate jdbc;
    private final BookingAvailabilityService availability;
    private final AppointmentRepository appointments;
    private final NotificationService notifications;

    public FreeTrialBookingService(JdbcTemplate jdbc, BookingAvailabilityService availability,
        AppointmentRepository appointments, NotificationService notifications) {
        this.jdbc = jdbc;
        this.availability = availability;
        this.appointments = appointments;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public boolean eligibilityUsed(UUID customerId) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.appointments
            WHERE customer_id=? AND booking_type='FREE_TRIAL'
            """, Integer.class, customerId);
        return count != null && count > 0;
    }

    @Transactional(readOnly = true)
    public int durationMinutes() {
        Integer duration = jdbc.queryForObject("""
            SELECT value::integer FROM auralife.practice_settings
            WHERE key='free_trial_duration_minutes'
            """, Integer.class);
        if (duration == null || duration < 1 || duration > 240) {
            throw new IllegalStateException("Free trial duration must be configured between 1 and 240 minutes.");
        }
        return duration;
    }

    @Transactional(readOnly = true)
    public List<AvailableDateResponse> availability(UUID healerId, LocalDate from, LocalDate to) {
        return availability.publicAvailability(healerId, from, to, durationMinutes());
    }

    @Transactional(readOnly = true)
    public Map<String, Long> analytics() {
        return jdbc.queryForObject("""
            SELECT count(*) AS total,
                   count(*) FILTER (WHERE a.status='PENDING') AS pending,
                   count(*) FILTER (WHERE a.status='CONFIRMED') AS confirmed,
                   count(*) FILTER (WHERE a.status='RESCHEDULED') AS rescheduled,
                   count(*) FILTER (WHERE a.status='COMPLETED') AS completed,
                   count(*) FILTER (WHERE a.status='CANCELLED') AS cancelled,
                   count(*) FILTER (WHERE a.status='REJECTED') AS rejected,
                   count(*) FILTER (WHERE a.status='NO_SHOW') AS no_show,
                   count(*) FILTER (WHERE EXISTS (
                       SELECT 1 FROM auralife.appointments paid
                       WHERE paid.customer_id=a.customer_id AND paid.booking_type='PAID'
                         AND paid.status IN ('CONFIRMED','RESCHEDULED','COMPLETED')
                         AND COALESCE(paid.scheduled_start_at,paid.requested_start_at)
                             > COALESCE(a.scheduled_start_at,a.requested_start_at)
                   )) AS converted
            FROM auralife.appointments a
            WHERE a.booking_type='FREE_TRIAL'
            """, (rs, row) -> Map.of(
                "total", rs.getLong("total"),
                "pending", rs.getLong("pending"),
                "confirmed", rs.getLong("confirmed"),
                "rescheduled", rs.getLong("rescheduled"),
                "completed", rs.getLong("completed"),
                "cancelled", rs.getLong("cancelled"),
                "rejected", rs.getLong("rejected"),
                "noShow", rs.getLong("no_show"),
                "converted", rs.getLong("converted")
            ));
    }

    @Transactional
    public Map<String, Object> create(UUID customerId, UUID caseId, OffsetDateTime startAt,
            String format, UUID requestedHealerId, String language, String concern,
            String instructions, String overrideReason, UUID actorId, String idempotencyKey) {
        if (customerId == null || caseId == null || startAt == null || !StringUtils.hasText(format)) {
            throw bad("CUSTOMER_CASE_TIME_REQUIRED", "Choose a customer, case, session format and appointment time.");
        }
        String normalizedFormat = format.trim().toUpperCase();
        if (!normalizedFormat.equals("DISTANCE") && !normalizedFormat.equals("IN_PERSON")) {
            throw bad("INVALID_TRIAL_FORMAT", "Choose Distance or In-Person for the trial session.");
        }
        if (!StringUtils.hasText(language) || !StringUtils.hasText(concern)) {
            throw bad("TRIAL_DETAILS_REQUIRED", "Enter the customer's preferred language and primary wellness concern.");
        }
        OffsetDateTime normalizedStartAt = IndiaTime.normalize(startAt);
        if (!normalizedStartAt.isAfter(OffsetDateTime.now(IndiaTime.ZONE))) {
            throw bad("TRIAL_TIME_MUST_BE_FUTURE", "Choose a future free trial appointment time.");
        }
        String key = StringUtils.hasText(idempotencyKey) ? idempotencyKey.trim() : UUID.randomUUID().toString();
        if (key.length() > 80) throw bad("INVALID_IDEMPOTENCY_KEY", "Idempotency keys must not exceed 80 characters.");
        jdbc.query("SELECT pg_advisory_xact_lock(hashtext(?))", (rs, row) -> null, key);
        Map<String, Object> repeated = jdbc.query("""
            SELECT id, booking_reference, status, booking_type, trial_duration_minutes,
                   customer_id, case_episode_id, healer_id, scheduled_start_at, scheduled_end_at,
                   session_type
            FROM auralife.appointments WHERE idempotency_key=?
            """, rs -> {
                if (!rs.next()) return null;
                if (!"FREE_TRIAL".equals(rs.getString("booking_type"))) {
                    throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                        "This idempotency key is already associated with a different booking.");
                }
                return Map.ofEntries(
                    Map.entry("id", rs.getObject("id", UUID.class)),
                    Map.entry("bookingReference", rs.getString("booking_reference")),
                    Map.entry("status", rs.getString("status")),
                    Map.entry("bookingType", "FREE_TRIAL"),
                    Map.entry("amount", 0), Map.entry("totalAmount", 0),
                    Map.entry("amountPayable", 0),
                    Map.entry("durationMinutes", rs.getInt("trial_duration_minutes")),
                    Map.entry("customerId", rs.getObject("customer_id", UUID.class)),
                    Map.entry("caseId", rs.getObject("case_episode_id", UUID.class)),
                    Map.entry("healerId", rs.getObject("healer_id", UUID.class)),
                    Map.entry("scheduledStartAt", rs.getObject("scheduled_start_at", OffsetDateTime.class)),
                    Map.entry("scheduledEndAt", rs.getObject("scheduled_end_at", OffsetDateTime.class)),
                    Map.entry("sessionFormat", rs.getString("session_type")),
                    Map.entry("timezone", IndiaTime.ZONE_ID)
                );
            }, key);
        if (repeated != null) {
            if (!customerId.equals(repeated.get("customerId"))
                    || !caseId.equals(repeated.get("caseId"))
                    || !normalizedStartAt.toInstant().equals(
                        ((OffsetDateTime) repeated.get("scheduledStartAt")).toInstant())
                    || !normalizedFormat.equals(repeated.get("sessionFormat"))) {
                throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                    "This idempotency key is already associated with a different trial booking.");
            }
            return repeated;
        }

        if (jdbc.query("SELECT id FROM auralife.customers WHERE id=? FOR UPDATE",
            (rs, row) -> rs.getObject("id", UUID.class), customerId).isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND", "Customer was not found.");
        }
        Map<String, Object> caseData = jdbc.query("""
            SELECT customer_id, program_id, status FROM auralife.case_episodes WHERE id=? FOR UPDATE
            """, rs -> {
                if (!rs.next()) return null;
                java.util.Map<String, Object> result = new java.util.HashMap<>();
                result.put("customerId", rs.getObject("customer_id", UUID.class));
                result.put("programId", rs.getObject("program_id", UUID.class));
                result.put("status", rs.getString("status"));
                return result;
            }, caseId);
        if (caseData == null || !customerId.equals(caseData.get("customerId"))) {
            throw bad("CASE_CUSTOMER_MISMATCH", "The selected case does not belong to this customer.");
        }
        if (caseData.get("programId") == null) {
            throw bad("CASE_PROGRAM_REQUIRED", "Select a program for this case before booking a trial.");
        }
        if ("COMPLETED".equals(caseData.get("status"))
            || "CLOSED".equals(caseData.get("status"))
            || "CANCELLED".equals(caseData.get("status"))
            || "ARCHIVED".equals(caseData.get("status"))) {
            throw bad("CASE_NOT_BOOKABLE", "This case cannot receive new bookings in its current status.");
        }
        boolean usedBefore = eligibilityUsed(customerId);
        boolean override = usedBefore && StringUtils.hasText(overrideReason);
        Integer previous = jdbc.queryForObject("SELECT count(*) FROM auralife.appointments WHERE customer_id=? AND booking_type='FREE_TRIAL'", Integer.class, customerId);
        if ((previous != null && previous > 0) && !override) {
            throw new ApiException(HttpStatus.CONFLICT, "FREE_TRIAL_ALREADY_USED", "This customer already has a free trial. Enter an override reason to continue.");
        }
        if (usedBefore && !StringUtils.hasText(overrideReason)) {
            throw new ApiException(HttpStatus.CONFLICT, "FREE_TRIAL_ALREADY_USED", "This customer already has a free trial. Enter an override reason to continue.");
        }

        int duration = durationMinutes();
        UUID healerId = requestedHealerId == null
            ? availability.resolveHealerForSlot(normalizedStartAt, duration) : requestedHealerId;
        if (healerId == null) {
            throw new ApiException(HttpStatus.CONFLICT, "TRIAL_SLOT_UNAVAILABLE", "The selected healer has no available slot at that time.");
        }
        String healerFormat = jdbc.query("""
            SELECT session_format FROM auralife.healers WHERE id=? AND active=true
            """, (rs, row) -> rs.getString("session_format"), healerId).stream().findFirst()
            .orElseThrow(() -> bad("HEALER_INACTIVE", "Choose an active healer."));
        if (!"BOTH".equals(healerFormat) && !normalizedFormat.equals(healerFormat)) {
            throw bad("HEALER_FORMAT_UNSUPPORTED", "Choose a healer who supports the selected session format.");
        }
        availability.lockSlot(healerId, normalizedStartAt, duration);
        if (!availability.validateBookingSlot(healerId, normalizedStartAt, duration, null)) {
            throw new ApiException(HttpStatus.CONFLICT, "TRIAL_SLOT_UNAVAILABLE", "The selected healer has no available slot at that time.");
        }

        UUID appointmentId = UUID.randomUUID();
        String reference = "AL-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        OffsetDateTime endAt = normalizedStartAt.plusMinutes(duration);
        String status = "CONFIRMED";
        jdbc.update("""
            INSERT INTO auralife.appointments(id, customer_id, program_id, healer_id, requested_start_at,
                scheduled_start_at, scheduled_end_at, timezone, session_type, status, request_source,
                booking_type, case_episode_id, booking_reference, idempotency_key, trial_primary_concern,
                trial_special_instructions, trial_duration_minutes, trial_override_reason, trial_language,
                wellness_program_id, duration_minutes, preferred_language, special_instructions,
                created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, 'Asia/Kolkata', ?, ?, 'ADMIN', 'FREE_TRIAL', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now(), now())
            """, appointmentId, customerId, caseData.get("programId"), healerId, normalizedStartAt,
            normalizedStartAt, endAt, normalizedFormat, status, caseId, reference, key, trim(concern),
            trim(instructions), duration, override ? overrideReason.trim() : null, trim(language),
            caseData.get("programId"), duration, trim(language), trim(instructions));
        jdbc.update("INSERT INTO auralife.appointment_status_history(appointment_id, new_status, changed_by) VALUES (?, ?, ?)", appointmentId, status, actorId);
        jdbc.update("""
            INSERT INTO auralife.free_trial_eligibility_history(customer_id, appointment_id, eligibility_override, override_reason)
            VALUES (?, ?, ?, ?)
            """, customerId, appointmentId, override, override ? overrideReason.trim() : null);
        jdbc.update("""
            INSERT INTO auralife.audit_logs(
                actor_user_id,actor_role,action,resource_type,resource_id,
                new_value,change_reason,operation_result,metadata)
            VALUES (?,'ADMIN','FREE_TRIAL_BOOKED','APPOINTMENT',?,
                jsonb_build_object('bookingReference',?,'customerId',?,'caseId',?,
                    'healerId',?,'scheduledStartAt',?,'durationMinutes',?,'override',?),
                ?, 'SUCCESS', jsonb_build_object('bookingType','FREE_TRIAL'))
            """, actorId, appointmentId, reference, customerId, caseId, healerId,
            normalizedStartAt, duration, override, override ? overrideReason.trim() : null);
        appointments.findById(appointmentId)
            .ifPresent(appointment -> notifications.enqueueAppointmentEvent(
                appointment, "CONFIRMATION"));
        return Map.ofEntries(Map.entry("id", appointmentId), Map.entry("bookingReference", reference),
            Map.entry("status", status), Map.entry("bookingType", "FREE_TRIAL"), Map.entry("amount", 0),
            Map.entry("totalAmount", 0), Map.entry("amountPayable", 0),
            Map.entry("durationMinutes", duration), Map.entry("customerId", customerId), Map.entry("caseId", caseId),
            Map.entry("healerId", healerId), Map.entry("scheduledStartAt", normalizedStartAt),
            Map.entry("scheduledEndAt", endAt), Map.entry("timezone", IndiaTime.ZONE_ID));
    }

    private String trim(String value) { return StringUtils.hasText(value) ? value.trim() : null; }
    private ApiException bad(String code, String message) { return new ApiException(HttpStatus.BAD_REQUEST, code, message); }
}
