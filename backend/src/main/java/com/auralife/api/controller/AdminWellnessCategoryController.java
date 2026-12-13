package com.auralife.api.controller;
import com.auralife.api.dto.*;
import com.auralife.api.service.WellnessCategoryService;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/admin/wellness")
public class AdminWellnessCategoryController{
 private final WellnessCategoryService service;
 public AdminWellnessCategoryController(WellnessCategoryService service){this.service=service;}
 @GetMapping("/categories") public List<WellnessCategoryResponse> categories(){return service.adminCategories();}
 @PostMapping("/categories") @ResponseStatus(HttpStatus.CREATED) public WellnessCategoryResponse createCategory(@Valid @RequestBody WellnessCategoryRequest r){return service.createCategory(r);}
 @PutMapping("/categories/{id}") public WellnessCategoryResponse updateCategory(@PathVariable UUID id,@Valid @RequestBody WellnessCategoryRequest r){return service.updateCategory(id,r);}
 @PatchMapping("/categories/{id}/status") public WellnessCategoryResponse categoryStatus(@PathVariable UUID id,@RequestParam boolean active){return service.setCategoryStatus(id,active);}
 @GetMapping("/subcategories") public List<WellnessSubcategoryResponse> subcategories(){return service.adminSubcategories();}
 @PostMapping("/subcategories") @ResponseStatus(HttpStatus.CREATED) public WellnessSubcategoryResponse createSubcategory(@Valid @RequestBody WellnessSubcategoryRequest r){return service.createSubcategory(r);}
 @PutMapping("/subcategories/{id}") public WellnessSubcategoryResponse updateSubcategory(@PathVariable UUID id,@Valid @RequestBody WellnessSubcategoryRequest r){return service.updateSubcategory(id,r);}
 @PatchMapping("/subcategories/{id}/status") public WellnessSubcategoryResponse subcategoryStatus(@PathVariable UUID id,@RequestParam boolean active){return service.setSubcategoryStatus(id,active);}
}
