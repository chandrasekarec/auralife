package com.auralife.api.repository;

import com.auralife.api.entity.HealerAvailabilityException;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HealerAvailabilityExceptionRepository extends JpaRepository<HealerAvailabilityException, UUID> {
    List<HealerAvailabilityException> findByHealerId(UUID healerId);
}
