package com.auralife.api.repository;

import com.auralife.api.entity.HealingPlanSession;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HealingPlanSessionRepository extends JpaRepository<HealingPlanSession, UUID> {
    List<HealingPlanSession> findByPlanIdAndPeriodMonthOrderBySlotIndexAsc(
        UUID planId,
        LocalDate periodMonth
    );

    long countByPlanIdAndPeriodMonth(UUID planId, LocalDate periodMonth);

    boolean existsByPlanIdAndScheduledStartAt(UUID planId, OffsetDateTime scheduledStartAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from HealingPlanSession session where session.id = :id")
    Optional<HealingPlanSession> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
        select session from HealingPlanSession session
        where session.plan.id = :planId
          and session.scheduledStartAt > :missedStart
        order by session.scheduledStartAt asc
        """)
    List<HealingPlanSession> findAllByPlanIdAndScheduledStartAtAfter(
        @Param("planId") UUID planId,
        @Param("missedStart") OffsetDateTime missedStart
    );
}
