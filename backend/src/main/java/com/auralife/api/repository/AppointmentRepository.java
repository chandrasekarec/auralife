package com.auralife.api.repository;

import com.auralife.api.entity.Appointment;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.entity.BookingType;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.time.LocalDate;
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

    List<Appointment> findByHealerIdAndScheduledStartAtBetweenOrderByScheduledStartAtAsc(
        UUID healerId,
        OffsetDateTime from,
        OffsetDateTime to
    );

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
          and (:appointmentId IS NULL OR appointment.id <> :appointmentId)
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

    @Query("""
        select count(appointment)
        from Appointment appointment
        where appointment.customer.id = :customerId
          and appointment.bookingType = :bookingType
          and appointment.status not in :excludedStatuses
          and appointment.requestedStartAt >= :from
          and appointment.requestedStartAt < :to
        """)
    long countCustomerBookingsInPeriod(
        @Param("customerId") UUID customerId,
        @Param("bookingType") BookingType bookingType,
        @Param("excludedStatuses") Collection<AppointmentStatus> excludedStatuses,
        @Param("from") OffsetDateTime from,
        @Param("to") OffsetDateTime to
    );

    @Query("""
        select count(appointment)
        from Appointment appointment
        where appointment.customer.id = :customerId
          and appointment.bookingType = com.auralife.api.entity.BookingType.THURSDAY_CAMP
          and appointment.campDate = :campDate
          and appointment.status not in :excludedStatuses
        """)
    long countCustomerCampBookingsOnDate(
        @Param("customerId") UUID customerId,
        @Param("campDate") LocalDate campDate,
        @Param("excludedStatuses") Collection<AppointmentStatus> excludedStatuses
    );

    @Query("""
        select count(appointment)
        from Appointment appointment
        where appointment.bookingType = com.auralife.api.entity.BookingType.THURSDAY_CAMP
          and appointment.campDate = :campDate
          and appointment.status not in :excludedStatuses
        """)
    long countCampBookingsOnDate(
        @Param("campDate") LocalDate campDate,
        @Param("excludedStatuses") Collection<AppointmentStatus> excludedStatuses
    );

    @Query("""
        select count(appointment)
        from Appointment appointment
        where appointment.healerId = :healerId
          and appointment.status in :statuses
          and appointment.scheduledStartAt >= :from
          and appointment.scheduledStartAt < :to
        """)
    long countConfirmedBookingsInPeriod(
        @Param("healerId") UUID healerId,
        @Param("statuses") Collection<AppointmentStatus> statuses,
        @Param("from") OffsetDateTime from,
        @Param("to") OffsetDateTime to
    );

    @Query("""
        select count(appointment)
        from Appointment appointment
        where appointment.healerId = :healerId
          and appointment.status in :statuses
          and appointment.scheduledStartAt >= :from
          and appointment.scheduledStartAt < :to
          and (:excludedAppointmentId IS NULL OR appointment.id <> :excludedAppointmentId)
        """)
    long countConfirmedBookingsInPeriodExcluding(
        @Param("healerId") UUID healerId,
        @Param("statuses") Collection<AppointmentStatus> statuses,
        @Param("from") OffsetDateTime from,
        @Param("to") OffsetDateTime to,
        @Param("excludedAppointmentId") UUID excludedAppointmentId
    );
}
