package com.auralife.api.repository;

import com.auralife.api.entity.Healer;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HealerRepository extends JpaRepository<Healer, UUID> {
    @Query("select healer from Healer healer where healer.user.id = :userId")
    Optional<Healer> findByUserId(@Param("userId") UUID userId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select healer from Healer healer where healer.id = :id and healer.active = true")
    Optional<Healer> findActiveByIdForUpdate(@Param("id") UUID id);
}
