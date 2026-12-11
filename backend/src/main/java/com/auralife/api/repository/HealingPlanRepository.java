package com.auralife.api.repository;

import com.auralife.api.entity.HealingPlan;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HealingPlanRepository extends JpaRepository<HealingPlan, UUID> {
    List<HealingPlan> findAllByOrderByCreatedAtDesc();

    Optional<HealingPlan> findByCustomerId(UUID customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select plan from HealingPlan plan where plan.id = :id")
    Optional<HealingPlan> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select plan from HealingPlan plan where plan.customer.id = :customerId")
    Optional<HealingPlan> findByCustomerIdForUpdate(@Param("customerId") UUID customerId);
}
