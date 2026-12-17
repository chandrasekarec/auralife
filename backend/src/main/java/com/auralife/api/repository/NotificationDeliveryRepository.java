package com.auralife.api.repository;

import com.auralife.api.entity.NotificationDelivery;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.EntityGraph;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, UUID> {
    Optional<NotificationDelivery> findByIdempotencyKey(String idempotencyKey);

    @EntityGraph(attributePaths = "appointment")
    Page<NotificationDelivery> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = "appointment")
    Optional<NotificationDelivery> findById(UUID id);

    @EntityGraph(attributePaths = "appointment")
    @Query("""
        select delivery from NotificationDelivery delivery
        where delivery.status in ('QUEUED', 'RETRY_PENDING')
          and delivery.nextAttemptAt <= :now
        order by delivery.nextAttemptAt asc
        """)
    List<NotificationDelivery> findDueDeliveries(@Param("now") Instant now, Pageable pageable);
}
