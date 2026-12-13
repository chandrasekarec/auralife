package com.auralife.api.dto;
import com.auralife.api.entity.WellnessCategory;
import java.util.UUID;
public record WellnessCategoryResponse(UUID id,String name,String slug,String description,int displayOrder,boolean active){
 public static WellnessCategoryResponse from(WellnessCategory c){return new WellnessCategoryResponse(c.getId(),c.getName(),c.getSlug(),c.getDescription(),c.getDisplayOrder(),c.isActive());}
}
