package com.auralife.api.repository;

import com.auralife.api.entity.Appointment;
import com.auralife.api.entity.AppointmentStatus;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {
    Page<Appointment> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<Appointment> findByCustomerUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Optional<Appointment> findByIdAndCustomerUserId(UUID appointmentId, UUID userId);

    Optional<Appointment> findByBookingReferenceAndCustomer_PhoneE164(String bookingReference, String phoneE164);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select appointment from Appointment appointment where appointment.id = :id")
    Optional<Appointment> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select appointment from Appointment appointment where appointment.idempotencyKey = :key")
    Optional<Appointment> findByIdempotencyKeyForUpdate(@Param("key") String key);

    boolean existsByIdempotencyKey(String key);

    @Query("""
        select appointment from Appointment appointment
        where appointment.status in :statuses
          and appointment.scheduledStartAt >= :from
          and appointment.scheduledStartAt < :to
        """)
    List<Appointment> findScheduledBetween(
        @Param("statuses") Collection<AppointmentStatus> statuses,
        @Param("from") OffsetDateTime from,
        @Param("to") OffsetDateTime to
    );

    @Query("""
        select count(appointment) > 0
        from Appointment appointment
        where appointment.healerId = :healerId
          and appointment.id <> :appointmentId
          and appointment.status in :statuses
          and appointment.scheduledStartAt < :endAt
          and appointment.scheduledEndAt > :startAt
        """)
    boolean hasScheduleConflict(
        @Param("healerId") UUID healerId,
        @Param("appointmentId") UUID appointmentId,
        @Param("statuses") Collection<AppointmentStatus> statuses,
        @Param("startAt") OffsetDateTime startAt,
        @Param("endAt") OffsetDateTime endAt
    );
}
