package com.auralife.api.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="wellness_subcategories")
public class WellnessSubcategory {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false)
    @JoinColumn(name="category_id",nullable=false) private WellnessCategory category;
    @Column(nullable=false,length=160) private String name;
    @Column(nullable=false,length=100,unique=true) private String slug;
    @Column(nullable=false,length=500) private String description="";
    @Column(name="display_order",nullable=false) private int displayOrder;
    @Column(name="is_active",nullable=false) private boolean active=true;
    @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
    @Column(name="updated_at",nullable=false) private Instant updatedAt;

    protected WellnessSubcategory(){}
    public WellnessSubcategory(WellnessCategory category,String name,String slug,String description,int displayOrder,boolean active){
        this.category=category;this.name=name;this.slug=slug;this.description=description;this.displayOrder=displayOrder;this.active=active;
    }
    @PrePersist void onCreate(){Instant now=Instant.now();createdAt=now;updatedAt=now;}
    @PreUpdate void onUpdate(){updatedAt=Instant.now();}
    public UUID getId(){return id;} public WellnessCategory getCategory(){return category;} public String getName(){return name;}
    public String getSlug(){return slug;} public String getDescription(){return description;} public int getDisplayOrder(){return displayOrder;} public boolean isActive(){return active;}
    public void setCategory(WellnessCategory category){this.category=category;} public void setName(String name){this.name=name;} public void setSlug(String slug){this.slug=slug;}
    public void setDescription(String description){this.description=description;} public void setDisplayOrder(int displayOrder){this.displayOrder=displayOrder;} public void setActive(boolean active){this.active=active;}
}
