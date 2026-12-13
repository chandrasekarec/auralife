package com.auralife.api.repository;
import com.auralife.api.entity.WellnessCategory;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface WellnessCategoryRepository extends JpaRepository<WellnessCategory,UUID>{
 List<WellnessCategory> findByActiveTrueOrderByDisplayOrderAscNameAsc();
 List<WellnessCategory> findAllByOrderByDisplayOrderAscNameAsc();
 boolean existsByNameIgnoreCase(String name);
 boolean existsBySlug(String slug);
 boolean existsByNameIgnoreCaseAndIdNot(String name,UUID id);
 boolean existsBySlugAndIdNot(String slug,UUID id);
}
