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
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "therapy_sessions")
public class TherapySession {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false, unique = true)
    private Appointment appointment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TherapySessionStatus status = TherapySessionStatus.SCHEDULED;

    @Column(name = "duration_minutes")
    private Short durationMinutes;

    @Column(name = "actual_start_at")
    private OffsetDateTime actualStartAt;

    @Column(name = "actual_end_at")
    private OffsetDateTime actualEndAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TherapySession() {
    }

    public TherapySession(Appointment appointment, Short durationMinutes) {
        this.appointment = appointment;
        this.durationMinutes = durationMinutes;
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

    public TherapySessionStatus getStatus() {
        return status;
    }

    public UUID getId() {
        return id;
    }

    public Appointment getAppointment() {
        return appointment;
    }

    public Short getDurationMinutes() {
        return durationMinutes;
    }

    public OffsetDateTime getActualStartAt() {
        return actualStartAt;
    }

    public OffsetDateTime getActualEndAt() {
        return actualEndAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setStatus(TherapySessionStatus status) {
        this.status = status;
    }

    public void setActualStartAt(OffsetDateTime actualStartAt) {
        this.actualStartAt = actualStartAt;
    }

    public void setActualEndAt(OffsetDateTime actualEndAt) {
        this.actualEndAt = actualEndAt;
    }
}
