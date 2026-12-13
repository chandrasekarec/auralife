package com.auralife.api.controller;
import com.auralife.api.dto.*;
import com.auralife.api.service.WellnessCategoryService;
import java.util.*;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/wellness")
public class PublicWellnessCategoryController{
 private final WellnessCategoryService service;
 public PublicWellnessCategoryController(WellnessCategoryService service){this.service=service;}
 @GetMapping("/categories") public List<WellnessCategoryResponse> categories(){return service.publicCategories();}
 @GetMapping("/categories/{categoryId}/subcategories") public List<WellnessSubcategoryResponse> subcategories(@PathVariable UUID categoryId){return service.publicSubcategories(categoryId);}
 @GetMapping("/subcategories/{subcategoryId}") public WellnessSubcategoryResponse subcategory(@PathVariable UUID subcategoryId){return service.publicSubcategory(subcategoryId);}
 @GetMapping("/subcategories/{subcategoryId}/programs") public List<WellnessProgramResponse> programs(@PathVariable UUID subcategoryId){return service.publicPrograms(subcategoryId);}
}
