package com.auralife.api.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "wellness_categories")
public class WellnessCategory {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(nullable=false,length=160,unique=true) private String name;
    @Column(nullable=false,length=100,unique=true) private String slug;
    @Column(nullable=false,length=500) private String description = "";
    @Column(name="display_order",nullable=false) private int displayOrder;
    @Column(name="is_active",nullable=false) private boolean active = true;
    @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
    @Column(name="updated_at",nullable=false) private Instant updatedAt;

    protected WellnessCategory() {}
    public WellnessCategory(String name,String slug,String description,int displayOrder,boolean active) {
        this.name=name; this.slug=slug; this.description=description; this.displayOrder=displayOrder; this.active=active;
    }
    @PrePersist void onCreate(){ Instant now=Instant.now();createdAt=now;updatedAt=now;}
    @PreUpdate void onUpdate(){updatedAt=Instant.now();}
    public UUID getId(){return id;} public String getName(){return name;} public String getSlug(){return slug;}
    public String getDescription(){return description;} public int getDisplayOrder(){return displayOrder;} public boolean isActive(){return active;}
    public void setName(String name){this.name=name;} public void setSlug(String slug){this.slug=slug;}
    public void setDescription(String description){this.description=description;} public void setDisplayOrder(int displayOrder){this.displayOrder=displayOrder;}
    public void setActive(boolean active){this.active=active;}
}
