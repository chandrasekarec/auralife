package com.auralife.api.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "programs")
public class Program {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "category_id")
    private UUID categoryId;

    @Column(nullable = false, unique = true, length = 100)
    private String slug;

    @Column(name = "price_amount", precision = 12, scale = 2)
    private BigDecimal priceAmount;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.CHAR)
    @Column(name = "currency", length = 3, columnDefinition = "char(3)")
    private String currency;

    @Column(name = "session_count")
    private Short sessionCount;

    @Column(name = "session_duration_minutes")
    private Short sessionDurationMinutes;

    @Column(nullable = false)
    private boolean active;

    @Column(nullable = false)
    private boolean published;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @ElementCollection
    @CollectionTable(
        name = "program_session_types",
        joinColumns = @JoinColumn(name = "program_id"),
        uniqueConstraints = @UniqueConstraint(columnNames = {"program_id", "session_type"})
    )
    @Enumerated(EnumType.STRING)
    @Column(name = "session_type", nullable = false, length = 20)
    private Set<SessionType> sessionTypes = new HashSet<>();

    protected Program() {
    }

    public Program(String slug) {
        this.slug = slug;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getSlug() {
        return slug;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public BigDecimal getPriceAmount() {
        return priceAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public Short getSessionCount() {
        return sessionCount;
    }

    public Short getSessionDurationMinutes() {
        return sessionDurationMinutes;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isPublished() {
        return published;
    }

    public Set<SessionType> getSessionTypes() {
        return sessionTypes;
    }

    public void setCategoryId(UUID categoryId) {
        this.categoryId = categoryId;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public void setPriceAmount(BigDecimal priceAmount) {
        this.priceAmount = priceAmount;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public void setSessionCount(Short sessionCount) {
        this.sessionCount = sessionCount;
    }

    public void setSessionDurationMinutes(Short sessionDurationMinutes) {
        this.sessionDurationMinutes = sessionDurationMinutes;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public void setPublished(boolean published) {
        this.published = published;
    }
}
