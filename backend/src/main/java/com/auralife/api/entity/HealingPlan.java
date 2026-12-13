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
import java.math.BigDecimal;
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

    @Column(name = "case_episode_id")
    private UUID caseEpisodeId;

    @Column(name = "lifecycle_stage", nullable = false, length = 24)
    private String lifecycleStage = "INITIAL";

    @Column(name = "active_session_count", nullable = false)
    private short activeSessionCount;

    @Column(name = "maintenance_plan", length = 8)
    private String maintenancePlan;

    @Column(name = "total_paid", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalPaid = BigDecimal.ZERO;

    @Column(name = "outstanding_balance", nullable = false, precision = 12, scale = 2)
    private BigDecimal outstandingBalance = BigDecimal.ZERO;

    @Column(name = "package_total", precision = 12, scale = 2)
    private BigDecimal packageTotal;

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

    public UUID getCaseEpisodeId() { return caseEpisodeId; }
    public String getLifecycleStage() { return lifecycleStage; }
    public short getActiveSessionCount() { return activeSessionCount; }
    public String getMaintenancePlan() { return maintenancePlan; }
    public BigDecimal getTotalPaid() { return totalPaid; }
    public BigDecimal getOutstandingBalance() { return outstandingBalance; }
    public BigDecimal getPackageTotal() { return packageTotal; }

    public void setCaseEpisodeId(UUID caseEpisodeId) { this.caseEpisodeId = caseEpisodeId; }
    public void setLifecycleStage(String lifecycleStage) { this.lifecycleStage = lifecycleStage; }
    public void setActiveSessionCount(short activeSessionCount) { this.activeSessionCount = activeSessionCount; }
    public void setMaintenancePlan(String maintenancePlan) { this.maintenancePlan = maintenancePlan; }
    public void setTotalPaid(BigDecimal totalPaid) { this.totalPaid = totalPaid; }
    public void setOutstandingBalance(BigDecimal outstandingBalance) { this.outstandingBalance = outstandingBalance; }
    public void setPackageTotal(BigDecimal packageTotal) { this.packageTotal = packageTotal; }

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
