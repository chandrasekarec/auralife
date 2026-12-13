package com.auralife.api.dto;
import com.auralife.api.entity.WellnessSubcategory;
import java.util.UUID;
public record WellnessSubcategoryResponse(UUID id,UUID categoryId,String name,String slug,String description,int displayOrder,boolean active){
 public static WellnessSubcategoryResponse from(WellnessSubcategory s){return new WellnessSubcategoryResponse(s.getId(),s.getCategory().getId(),s.getName(),s.getSlug(),s.getDescription(),s.getDisplayOrder(),s.isActive());}
}
