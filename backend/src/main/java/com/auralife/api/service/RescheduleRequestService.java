package com.auralife.api.service;

import com.auralife.api.dto.AppointmentStatusUpdateRequest;
import com.auralife.api.dto.RescheduleRequestCreateRequest;
import com.auralife.api.dto.RescheduleRequestDecisionRequest;
import com.auralife.api.dto.RescheduleRequestResponse;
import com.auralife.api.entity.Appointment;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.AppointmentRepository;
import com.auralife.api.repository.HealerRepository;
import com.auralife.api.time.IndiaTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class RescheduleRequestService {
    private final JdbcTemplate jdbcTemplate;
    private final AppointmentRepository appointmentRepository;
    private final HealerRepository healerRepository;
    private final AppointmentService appointmentService;
    private final NotificationService notificationService;

    public RescheduleRequestService(
        JdbcTemplate jdbcTemplate,
        AppointmentRepository appointmentRepository,
        HealerRepository healerRepository,
        AppointmentService appointmentService,
        NotificationService notificationService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.appointmentRepository = appointmentRepository;
        this.healerRepository = healerRepository;
        this.appointmentService = appointmentService;
        this.notificationService = notificationService;
    }

    @Transactional
    public RescheduleRequestResponse createCustomerRequest(
        UUID appointmentId,
        UUID userId,
        RescheduleRequestCreateRequest request
    ) {
        appointmentRepository.findByIdAndCustomerUserId(appointmentId, userId)
            .orElseThrow(() -> notFound());
        return create(appointmentId, userId, "CUSTOMER", request);
    }

    @Transactional
    public RescheduleRequestResponse createHealerRequest(
        UUID appointmentId,
        UUID userId,
        RescheduleRequestCreateRequest request
    ) {
        var healer = healerRepository.findByUserId(userId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "HEALER_PROFILE_NOT_FOUND", "Healer profile was not found."
            ));
        Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
            .orElseThrow(() -> notFound());
        if (!healer.getId().equals(appointment.getHealerId())) {
            throw notFound();
        }
        return createLocked(appointment, userId, "HEALER", request);
    }

    @Transactional(readOnly = true)
    public List<RescheduleRequestResponse> customerRequests(UUID appointmentId, UUID userId) {
        appointmentRepository.findByIdAndCustomerUserId(appointmentId, userId)
            .orElseThrow(() -> notFound());
        return jdbcTemplate.query("""
            SELECT r.id, r.appointment_id, a.booking_reference, c.id AS customer_id,
                   c.full_name AS customer_name, a.case_episode_id AS case_id,
                   ce.case_ref AS case_reference, a.scheduled_start_at AS original_appointment_at,
                   a.healer_id, h.display_name AS healer_name, a.session_type, a.booking_type,
                   r.requested_by, r.requested_by_role, r.reason, r.remarks, r.status,
                   r.approved_by, r.rejected_by, r.requested_at, r.decided_at, r.decision_notes
            FROM auralife.appointment_reschedule_requests r
            JOIN auralife.appointments a ON a.id = r.appointment_id
            JOIN auralife.customers c ON c.id = a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            WHERE r.appointment_id = ?
            ORDER BY r.requested_at DESC
            """, (rs, row) -> toResponse(rs), appointmentId);
    }

    @Transactional(readOnly = true)
    public List<RescheduleRequestResponse> healerRequests(UUID appointmentId, UUID userId) {
        var healer = healerRepository.findByUserId(userId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "HEALER_PROFILE_NOT_FOUND", "Healer profile was not found."
            ));
        Appointment appointment = appointmentRepository.findById(appointmentId)
            .orElseThrow(() -> notFound());
        if (!healer.getId().equals(appointment.getHealerId())) {
            throw notFound();
        }
        return jdbcTemplate.query("""
            SELECT r.id, r.appointment_id, a.booking_reference, c.id AS customer_id,
                   c.full_name AS customer_name, a.case_episode_id AS case_id,
                   ce.case_ref AS case_reference, a.scheduled_start_at AS original_appointment_at,
                   a.healer_id, h.display_name AS healer_name, a.session_type, a.booking_type,
                   r.requested_by, r.requested_by_role, r.reason, r.remarks, r.status,
                   r.approved_by, r.rejected_by, r.requested_at, r.decided_at, r.decision_notes
            FROM auralife.appointment_reschedule_requests r
            JOIN auralife.appointments a ON a.id = r.appointment_id
            JOIN auralife.customers c ON c.id = a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            WHERE r.appointment_id = ?
            ORDER BY r.requested_at DESC
            """, (rs, row) -> toResponse(rs), appointmentId);
    }

    @Transactional(readOnly = true)
    public List<RescheduleRequestResponse> healerAllRequests(UUID userId) {
        var healer = healerRepository.findByUserId(userId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "HEALER_PROFILE_NOT_FOUND", "Healer profile was not found."
            ));
        return jdbcTemplate.query("""
            SELECT r.id, r.appointment_id, a.booking_reference, c.id AS customer_id,
                   c.full_name AS customer_name, a.case_episode_id AS case_id,
                   ce.case_ref AS case_reference, a.scheduled_start_at AS original_appointment_at,
                   a.healer_id, h.display_name AS healer_name, a.session_type, a.booking_type,
                   r.requested_by, r.requested_by_role, r.reason, r.remarks, r.status,
                   r.approved_by, r.rejected_by, r.requested_at, r.decided_at, r.decision_notes
            FROM auralife.appointment_reschedule_requests r
            JOIN auralife.appointments a ON a.id = r.appointment_id
            JOIN auralife.customers c ON c.id = a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            WHERE a.healer_id = ?
            ORDER BY CASE WHEN r.status = 'PENDING' THEN 0 ELSE 1 END, r.requested_at DESC
            """, (rs, row) -> toResponse(rs), healer.getId());
    }

    @Transactional(readOnly = true)
    public List<RescheduleRequestResponse> listAdminRequests(String status) {
        if (StringUtils.hasText(status) && !List.of("PENDING", "APPROVED", "REJECTED", "WITHDRAWN").contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST_STATUS", "Choose a valid reschedule request status.");
        }
        return jdbcTemplate.query("""
            SELECT r.id, r.appointment_id, a.booking_reference, c.id AS customer_id,
                   c.full_name AS customer_name, a.case_episode_id AS case_id,
                   ce.case_ref AS case_reference, a.scheduled_start_at AS original_appointment_at,
                   a.healer_id, h.display_name AS healer_name, a.session_type, a.booking_type,
                   r.requested_by, r.requested_by_role, r.reason, r.remarks, r.status,
                   r.approved_by, r.rejected_by, r.requested_at, r.decided_at, r.decision_notes
            FROM auralife.appointment_reschedule_requests r
            JOIN auralife.appointments a ON a.id = r.appointment_id
            JOIN auralife.customers c ON c.id = a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            WHERE (CAST(? AS varchar) IS NULL OR r.status = ?)
            ORDER BY CASE WHEN r.status = 'PENDING' THEN 0 ELSE 1 END, r.requested_at DESC
            """, (rs, row) -> toResponse(rs), nullable(status), nullable(status));
    }

    @Transactional
    public RescheduleRequestResponse decide(
        UUID requestId,
        RescheduleRequestDecisionRequest request,
        UUID actorId
    ) {
        RescheduleRequestResponse pending = jdbcTemplate.query("""
            SELECT r.id, r.appointment_id, a.booking_reference, c.id AS customer_id,
                   c.full_name AS customer_name, a.case_episode_id AS case_id,
                   ce.case_ref AS case_reference, a.scheduled_start_at AS original_appointment_at,
                   a.healer_id, h.display_name AS healer_name, a.session_type, a.booking_type,
                   r.requested_by, r.requested_by_role, r.reason, r.remarks, r.status,
                   r.approved_by, r.rejected_by, r.requested_at, r.decided_at, r.decision_notes
            FROM auralife.appointment_reschedule_requests r
            JOIN auralife.appointments a ON a.id = r.appointment_id
            JOIN auralife.customers c ON c.id = a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            WHERE r.id = ? AND r.status = 'PENDING'
            FOR UPDATE OF r
            """, (rs, row) -> toResponse(rs), requestId)
            .stream().findFirst()
            .orElseThrow(() -> new ApiException(
                HttpStatus.CONFLICT, "RESCHEDULE_REQUEST_NOT_PENDING",
                "The reschedule request is no longer pending or does not exist."
            ));

        OffsetDateTime now = OffsetDateTime.now(IndiaTime.ZONE);
        if (request.decision() == RescheduleRequestDecisionRequest.Decision.APPROVED) {
            if (request.healerId() == null || request.scheduledStartAt() == null) {
                throw new ApiException(
                    HttpStatus.BAD_REQUEST, "RESCHEDULE_SCHEDULE_REQUIRED",
                    "Choose an active healer and an available replacement time before approval."
                );
            }
            String reason = pending.reason()
                + (StringUtils.hasText(pending.remarks()) ? " — " + pending.remarks().trim() : "");
            appointmentService.updateStatus(pending.appointmentId(), new AppointmentStatusUpdateRequest(
                AppointmentStatus.RESCHEDULED,
                request.healerId(),
                request.scheduledStartAt(),
                reason
            ), actorId);
            jdbcTemplate.update("""
                UPDATE auralife.appointment_schedule_change_history
                SET reschedule_request_id = ?, requested_by = ?, approved_by = ?
                WHERE id = (
                    SELECT id FROM auralife.appointment_schedule_change_history
                    WHERE appointment_id = ? AND changed_by = ?
                    ORDER BY changed_at DESC, id DESC
                    LIMIT 1
                )
                """, requestId, pending.requestedBy(), actorId, pending.appointmentId(), actorId);
        }

        jdbcTemplate.update("""
            UPDATE auralife.appointment_reschedule_requests
            SET status = ?, approved_by = ?, rejected_by = ?, decided_at = ?,
                decision_notes = ?
            WHERE id = ? AND status = 'PENDING'
            """, request.decision().name(),
            request.decision() == RescheduleRequestDecisionRequest.Decision.APPROVED ? actorId : null,
            request.decision() == RescheduleRequestDecisionRequest.Decision.REJECTED ? actorId : null,
            now, trimToNull(request.decisionNotes()), requestId);
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (actor_user_id, action, resource_type, resource_id, metadata)
            VALUES (?, ?, 'APPOINTMENT_RESCHEDULE_REQUEST', ?,
                    jsonb_build_object('appointmentId', ?, 'decision', ?, 'decisionNotes', ?))
            """, actorId, "RESCHEDULE_REQUEST_" + request.decision().name(), requestId,
            pending.appointmentId(), request.decision().name(), trimToNull(request.decisionNotes()));

        return findRequest(requestId);
    }

    private RescheduleRequestResponse create(
        UUID appointmentId,
        UUID userId,
        String role,
        RescheduleRequestCreateRequest request
    ) {
        Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
            .orElseThrow(() -> notFound());
        if ("CUSTOMER".equals(role) && !appointment.getCustomer().getUser().getId().equals(userId)) {
            throw notFound();
        }
        return createLocked(appointment, userId, role, request);
    }

    private RescheduleRequestResponse createLocked(
        Appointment appointment,
        UUID userId,
        String role,
        RescheduleRequestCreateRequest request
    ) {
        if (!List.of(AppointmentStatus.CONFIRMED, AppointmentStatus.RESCHEDULED, AppointmentStatus.NO_SHOW)
            .contains(appointment.getStatus())) {
            throw new ApiException(
                HttpStatus.CONFLICT, "APPOINTMENT_NOT_RESCHEDULABLE",
                "Only a confirmed, rescheduled, or explicitly recorded no-show appointment can be rescheduled."
            );
        }
        Boolean pending = jdbcTemplate.queryForObject("""
            SELECT EXISTS (
                SELECT 1 FROM auralife.appointment_reschedule_requests
                WHERE appointment_id = ? AND status = 'PENDING'
            )
            """, Boolean.class, appointment.getId());
        if (Boolean.TRUE.equals(pending)) {
            throw new ApiException(
                HttpStatus.CONFLICT, "RESCHEDULE_REQUEST_ALREADY_PENDING",
                "A reschedule request is already pending for this appointment."
            );
        }
        UUID requestId = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.appointment_reschedule_requests (
                appointment_id, requested_by, requested_by_role, reason, remarks)
            VALUES (?, ?, ?, ?, ?)
            RETURNING id
            """, UUID.class, appointment.getId(), userId, role,
            request.reason().trim(), trimToNull(request.remarks()));
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (actor_user_id, action, resource_type, resource_id, metadata)
            VALUES (?, 'RESCHEDULE_REQUEST_SUBMITTED', 'APPOINTMENT_RESCHEDULE_REQUEST', ?,
                    jsonb_build_object('appointmentId', ?, 'requestedByRole', ?, 'reason', ?))
            """, userId, requestId, appointment.getId(), role, request.reason().trim());
        notificationService.enqueueAppointmentEvent(appointment, "RESCHEDULE_REQUESTED");
        return findRequest(requestId);
    }

    private RescheduleRequestResponse findRequest(UUID requestId) {
        return jdbcTemplate.query("""
            SELECT r.id, r.appointment_id, a.booking_reference, c.id AS customer_id,
                   c.full_name AS customer_name, a.case_episode_id AS case_id,
                   ce.case_ref AS case_reference, a.scheduled_start_at AS original_appointment_at,
                   a.healer_id, h.display_name AS healer_name, a.session_type, a.booking_type,
                   r.requested_by, r.requested_by_role, r.reason, r.remarks, r.status,
                   r.approved_by, r.rejected_by, r.requested_at, r.decided_at, r.decision_notes
            FROM auralife.appointment_reschedule_requests r
            JOIN auralife.appointments a ON a.id = r.appointment_id
            JOIN auralife.customers c ON c.id = a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            WHERE r.id = ?
            """, (rs, row) -> toResponse(rs), requestId)
            .stream().findFirst()
            .orElseThrow(() -> new ApiException(
                HttpStatus.INTERNAL_SERVER_ERROR, "RESCHEDULE_REQUEST_SAVE_FAILED",
                "The reschedule request could not be loaded."
            ));
    }

    private RescheduleRequestResponse toResponse(java.sql.ResultSet rs) throws java.sql.SQLException {
        OffsetDateTime original = rs.getObject("original_appointment_at", OffsetDateTime.class);
        OffsetDateTime requestedAt = rs.getObject("requested_at", OffsetDateTime.class);
        OffsetDateTime decidedAt = rs.getObject("decided_at", OffsetDateTime.class);
        return new RescheduleRequestResponse(
            rs.getObject("id", UUID.class),
            rs.getObject("appointment_id", UUID.class),
            rs.getString("booking_reference"),
            rs.getObject("customer_id", UUID.class),
            rs.getString("customer_name"),
            rs.getObject("case_id", UUID.class),
            rs.getString("case_reference"),
            original == null ? null : IndiaTime.normalize(original),
            rs.getObject("healer_id", UUID.class),
            rs.getString("healer_name"),
            rs.getString("session_type"),
            rs.getString("booking_type"),
            rs.getObject("requested_by", UUID.class),
            rs.getString("requested_by_role"),
            rs.getString("reason"),
            rs.getString("remarks"),
            rs.getString("status"),
            rs.getObject("approved_by", UUID.class),
            rs.getObject("rejected_by", UUID.class),
            requestedAt == null ? null : IndiaTime.normalize(requestedAt),
            decidedAt == null ? null : IndiaTime.normalize(decidedAt),
            rs.getString("decision_notes")
        );
    }

    private Object nullable(String value) {
        return StringUtils.hasText(value) ? value : null;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private ApiException notFound() {
        return new ApiException(
            HttpStatus.NOT_FOUND, "APPOINTMENT_NOT_FOUND", "Appointment was not found."
        );
    }
}
