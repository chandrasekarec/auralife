package com.auralife.api.repository;

import com.auralife.api.entity.WellnessProgram;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WellnessProgramRepository extends JpaRepository<WellnessProgram, UUID> {
    List<WellnessProgram> findBySubcategoryIdAndActiveTrueOrderByDisplayOrderAscNameAsc(UUID subcategoryId);
}
