package com.auralife.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "healing_plans")
public class HealingPlan {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "healer_id", nullable = false)
    private Healer healer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "program_id", nullable = false)
    private Program program;

    @Column(name = "monthly_frequency", nullable = false)
    private int monthlyFrequency;

    @Enumerated(EnumType.STRING)
    @Column(name = "session_type", nullable = false, length = 20)
    private SessionType sessionType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HealingPlanStatus status = HealingPlanStatus.PENDING_PAYMENT;

    @Column(name = "starts_on", nullable = false)
    private LocalDate startsOn;

    @Column(name = "ends_on")
    private LocalDate endsOn;

    @Column(name = "payment_verified_at")
    private OffsetDateTime paymentVerifiedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected HealingPlan() {
    }

    public HealingPlan(
        Customer customer,
        Healer healer,
        Program program,
        int monthlyFrequency,
        SessionType sessionType,
        LocalDate startsOn,
        LocalDate endsOn
    ) {
        this.customer = customer;
        this.healer = healer;
        this.program = program;
        this.monthlyFrequency = monthlyFrequency;
        this.sessionType = sessionType;
        this.startsOn = startsOn;
        this.endsOn = endsOn;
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

    public Customer getCustomer() {
        return customer;
    }

    public Healer getHealer() {
        return healer;
    }

    public Program getProgram() {
        return program;
    }

    public int getMonthlyFrequency() {
        return monthlyFrequency;
    }

    public SessionType getSessionType() {
        return sessionType;
    }

    public HealingPlanStatus getStatus() {
        return status;
    }

    public LocalDate getStartsOn() {
        return startsOn;
    }

    public LocalDate getEndsOn() {
        return endsOn;
    }

    public OffsetDateTime getPaymentVerifiedAt() {
        return paymentVerifiedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setHealer(Healer healer) {
        this.healer = healer;
    }

    public void setProgram(Program program) {
        this.program = program;
    }

    public void setMonthlyFrequency(int monthlyFrequency) {
        this.monthlyFrequency = monthlyFrequency;
    }

    public void setSessionType(SessionType sessionType) {
        this.sessionType = sessionType;
    }

    public void setStatus(HealingPlanStatus status) {
        this.status = status;
    }

    public void setStartsOn(LocalDate startsOn) {
        this.startsOn = startsOn;
    }

    public void setEndsOn(LocalDate endsOn) {
        this.endsOn = endsOn;
    }

    public void setPaymentVerifiedAt(OffsetDateTime paymentVerifiedAt) {
        this.paymentVerifiedAt = paymentVerifiedAt;
    }
}
