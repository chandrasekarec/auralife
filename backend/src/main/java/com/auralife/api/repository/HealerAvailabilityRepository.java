package com.auralife.api.repository;

import com.auralife.api.entity.HealerAvailability;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HealerAvailabilityRepository extends JpaRepository<HealerAvailability, UUID> {
    List<HealerAvailability> findByHealerIdAndActiveTrue(UUID healerId);
}
