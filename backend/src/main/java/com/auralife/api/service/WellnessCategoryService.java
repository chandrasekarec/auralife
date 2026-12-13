package com.auralife.api.service;
import com.auralife.api.dto.*;
import com.auralife.api.entity.*;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WellnessCategoryService {
 private final WellnessCategoryRepository categories; private final WellnessSubcategoryRepository subcategories; private final WellnessProgramRepository programs; private final AppointmentRepository appointments;
 public WellnessCategoryService(WellnessCategoryRepository categories,WellnessSubcategoryRepository subcategories,WellnessProgramRepository programs,AppointmentRepository appointments){this.categories=categories;this.subcategories=subcategories;this.programs=programs;this.appointments=appointments;}
 @Transactional(readOnly=true) public List<WellnessCategoryResponse> publicCategories(){return categories.findByActiveTrueOrderByDisplayOrderAscNameAsc().stream().map(WellnessCategoryResponse::from).toList();}
 @Transactional(readOnly=true) public List<WellnessSubcategoryResponse> publicSubcategories(UUID categoryId){category(categoryId,true);return subcategories.findByCategoryIdAndActiveTrueOrderByDisplayOrderAscNameAsc(categoryId).stream().map(WellnessSubcategoryResponse::from).toList();}
 @Transactional(readOnly=true) public WellnessSubcategoryResponse publicSubcategory(UUID id){return WellnessSubcategoryResponse.from(subcategory(id,true));}
 @Transactional(readOnly=true) public List<WellnessProgramResponse> publicPrograms(UUID subcategoryId){subcategory(subcategoryId,true);return programs.findBySubcategoryIdAndActiveTrueOrderByDisplayOrderAscNameAsc(subcategoryId).stream().map(WellnessProgramResponse::from).toList();}
 @Transactional(readOnly=true) public List<WellnessCategoryResponse> adminCategories(){return categories.findAllByOrderByDisplayOrderAscNameAsc().stream().map(WellnessCategoryResponse::from).toList();}
 @Transactional(readOnly=true) public List<WellnessSubcategoryResponse> adminSubcategories(){return subcategories.findAllByOrderByCategoryDisplayOrderAscDisplayOrderAscNameAsc().stream().map(WellnessSubcategoryResponse::from).toList();}
 @Transactional public WellnessCategoryResponse createCategory(WellnessCategoryRequest r){validateCategory(r,null);return WellnessCategoryResponse.from(categories.save(new WellnessCategory(r.name().trim(),r.slug().trim(),r.description()==null?"":r.description().trim(),r.displayOrder(),r.active())));}
 @Transactional public WellnessCategoryResponse updateCategory(UUID id,WellnessCategoryRequest r){validateCategory(r,id);WellnessCategory c=category(id,false);c.setName(r.name().trim());c.setSlug(r.slug().trim());c.setDescription(r.description()==null?"":r.description().trim());c.setDisplayOrder(r.displayOrder());c.setActive(r.active());return WellnessCategoryResponse.from(categories.save(c));}
 @Transactional public WellnessCategoryResponse setCategoryStatus(UUID id,boolean active){WellnessCategory c=category(id,false);c.setActive(active);return WellnessCategoryResponse.from(categories.save(c));}
 @Transactional public WellnessSubcategoryResponse createSubcategory(WellnessSubcategoryRequest r){validateSubcategory(r,null);WellnessSubcategory s=new WellnessSubcategory(category(r.categoryId(),false),r.name().trim(),r.slug().trim(),r.description()==null?"":r.description().trim(),r.displayOrder(),r.active());return WellnessSubcategoryResponse.from(subcategories.save(s));}
 @Transactional public WellnessSubcategoryResponse updateSubcategory(UUID id,WellnessSubcategoryRequest r){validateSubcategory(r,id);WellnessSubcategory s=subcategory(id,false);s.setCategory(category(r.categoryId(),false));s.setName(r.name().trim());s.setSlug(r.slug().trim());s.setDescription(r.description()==null?"":r.description().trim());s.setDisplayOrder(r.displayOrder());s.setActive(r.active());return WellnessSubcategoryResponse.from(subcategories.save(s));}
 @Transactional public WellnessSubcategoryResponse setSubcategoryStatus(UUID id,boolean active){WellnessSubcategory s=subcategory(id,false);s.setActive(active);return WellnessSubcategoryResponse.from(subcategories.save(s));}
 private void validateCategory(WellnessCategoryRequest r,UUID id){if(id==null?(categories.existsByNameIgnoreCase(r.name().trim())||categories.existsBySlug(r.slug().trim())):(categories.existsByNameIgnoreCaseAndIdNot(r.name().trim(),id)||categories.existsBySlugAndIdNot(r.slug().trim(),id)))throw conflict("WELLNESS_CATEGORY_EXISTS","A wellness category with this name or slug already exists.");}
 private void validateSubcategory(WellnessSubcategoryRequest r,UUID id){if(id==null?(subcategories.existsByCategoryIdAndNameIgnoreCase(r.categoryId(),r.name().trim())||subcategories.existsBySlug(r.slug().trim())):(subcategories.existsByCategoryIdAndNameIgnoreCaseAndIdNot(r.categoryId(),r.name().trim(),id)||subcategories.existsBySlugAndIdNot(r.slug().trim(),id)))throw conflict("WELLNESS_SUBCATEGORY_EXISTS","A wellness subcategory with this name or slug already exists.");}
 private WellnessCategory category(UUID id,boolean publicOnly){return categories.findById(id).filter(c->!publicOnly||c.isActive()).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"WELLNESS_CATEGORY_NOT_FOUND","Wellness category was not found or is inactive."));}
 private WellnessSubcategory subcategory(UUID id,boolean publicOnly){return subcategories.findById(id).filter(s->!publicOnly||s.isActive()).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"WELLNESS_SUBCATEGORY_NOT_FOUND","Wellness subcategory was not found or is inactive."));}
 private ApiException conflict(String code,String msg){return new ApiException(HttpStatus.CONFLICT,code,msg);}
}
