package com.auralife.api.repository;
import com.auralife.api.entity.WellnessSubcategory;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface WellnessSubcategoryRepository extends JpaRepository<WellnessSubcategory,UUID>{
 List<WellnessSubcategory> findByCategoryIdAndActiveTrueOrderByDisplayOrderAscNameAsc(UUID categoryId);
 List<WellnessSubcategory> findAllByOrderByCategoryDisplayOrderAscDisplayOrderAscNameAsc();
 boolean existsByCategoryIdAndNameIgnoreCase(UUID categoryId,String name);
 boolean existsBySlug(String slug);
 boolean existsByCategoryIdAndNameIgnoreCaseAndIdNot(UUID categoryId,String name,UUID id);
 boolean existsBySlugAndIdNot(String slug,UUID id);
 long countByCategoryId(UUID categoryId);
}
