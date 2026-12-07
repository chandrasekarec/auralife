package com.auralife.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "appointment_consents")
public class AppointmentConsent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false)
    private Appointment appointment;

    @Column(name = "consent_type", nullable = false, length = 32)
    private String consentType;

    @Column(name = "policy_version", nullable = false, length = 80)
    private String policyVersion;

    @Column(name = "accepted_at", nullable = false, updatable = false)
    private Instant acceptedAt;

    protected AppointmentConsent() {
    }

    public AppointmentConsent(Appointment appointment, String consentType, String policyVersion) {
        this.appointment = appointment;
        this.consentType = consentType;
        this.policyVersion = policyVersion;
    }

    @PrePersist
    void onCreate() {
        acceptedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public Appointment getAppointment() {
        return appointment;
    }

    public String getConsentType() {
        return consentType;
    }

    public String getPolicyVersion() {
        return policyVersion;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }
}
