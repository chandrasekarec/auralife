package com.auralife.api.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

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

@Entity
@Table(name = "appointments")
public class Appointment {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "program_id", nullable = false)
    private Program program;

    @Column(name = "healer_id")
    private UUID healerId;

    @Column(name = "case_episode_id")
    private UUID caseEpisodeId;

    @Column(name = "requested_start_at", nullable = false)
    private OffsetDateTime requestedStartAt;

    @Column(name = "scheduled_start_at")
    private OffsetDateTime scheduledStartAt;

    @Column(name = "scheduled_end_at")
    private OffsetDateTime scheduledEndAt;

    @Column(nullable = false, length = 64)
    private String timezone;

    @Enumerated(EnumType.STRING)
    @Column(name = "session_type", nullable = false, length = 20)
    private SessionType sessionType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AppointmentStatus status = AppointmentStatus.PENDING;

    @Column(name = "request_source", nullable = false, length = 24)
    private String requestSource;

    @Enumerated(EnumType.STRING)
    @Column(name = "booking_type", nullable = false, length = 20)
    private BookingType bookingType = BookingType.PAID;

    @Column(name = "camp_date")
    private LocalDate campDate;

    @Column(name = "healing_purpose", length = 500)
    private String healingPurpose;

    @Column(name = "preferred_time_slot", length = 80)
    private String preferredTimeSlot;

    @Column(name = "client_photo_url")
    private String clientPhotoUrl;

    @Column(name = "duration_minutes")
    private Short durationMinutes;

    @Column(name = "preferred_language", length = 32)
    private String preferredLanguage;

    @Column(name = "special_instructions")
    private String specialInstructions;

    @Column(name = "supporting_document_names", columnDefinition = "jsonb")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    private String supportingDocumentNames;

    @Column(name = "wellness_category_id")
    private UUID wellnessCategoryId;

    @Column(name = "wellness_subcategory_id")
    private UUID wellnessSubcategoryId;

    @Column(name = "wellness_program_id")
    private UUID wellnessProgramId;

    @Column(name = "idempotency_key", unique = true, length = 80)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", length = 64, columnDefinition = "char(64)", insertable = true, updatable = true)
@org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.CHAR)
    private String requestFingerprint;

    @Column(name = "booking_reference", nullable = false, unique = true, length = 20)
    private String bookingReference;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Appointment() {
    }

    public Appointment(
        Customer customer,
        Program program,
        OffsetDateTime requestedStartAt,
        String timezone,
        SessionType sessionType,
        String requestSource,
        String idempotencyKey,
        String requestFingerprint,
        BookingType bookingType
    ) {
        this.customer = customer;
        this.program = program;
        this.requestedStartAt = requestedStartAt;
        this.timezone = timezone;
        this.sessionType = sessionType;
        this.requestSource = requestSource;
        this.idempotencyKey = idempotencyKey;
        this.requestFingerprint = requestFingerprint;
        this.bookingType = bookingType;
        this.bookingReference = "AL-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        this.status = AppointmentStatus.PENDING;
    }

    public Appointment(
        Customer customer,
        Program program,
        OffsetDateTime requestedStartAt,
        String timezone,
        SessionType sessionType,
        String requestSource,
        String idempotencyKey,
        String requestFingerprint,
        BookingType bookingType,
        LocalDate campDate
    ) {
        this(
            customer,
            program,
            requestedStartAt,
            timezone,
            sessionType,
            requestSource,
            idempotencyKey,
            requestFingerprint,
            bookingType
        );
        this.campDate = campDate;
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

    public Program getProgram() {
        return program;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public String getRequestSource() {
        return requestSource;
    }

    public BookingType getBookingType() {
        return bookingType;
    }

    public LocalDate getCampDate() {
        return campDate;
    }

    public String getHealingPurpose() {
        return healingPurpose;
    }

    public String getPreferredTimeSlot() {
        return preferredTimeSlot;
    }

    public String getClientPhotoUrl() {
        return clientPhotoUrl;
    }

    public void setDistanceHealingDetails(String healingPurpose, String preferredTimeSlot, String clientPhotoUrl) {
        this.healingPurpose = healingPurpose;
        this.preferredTimeSlot = preferredTimeSlot;
        this.clientPhotoUrl = clientPhotoUrl;
    }

    public void setWellnessSelection(UUID categoryId, UUID subcategoryId, UUID programId) {
        this.wellnessCategoryId = categoryId;
        this.wellnessSubcategoryId = subcategoryId;
        this.wellnessProgramId = programId;
    }

    public void setBookingDetails(
        Short durationMinutes,
        String preferredLanguage,
        String specialInstructions,
        String supportingDocumentNames
    ) {
        this.durationMinutes = durationMinutes;
        this.preferredLanguage = preferredLanguage;
        this.specialInstructions = specialInstructions;
        this.supportingDocumentNames = supportingDocumentNames;
    }

    public Short getDurationMinutes() {
        return durationMinutes;
    }

    public String getPreferredLanguage() {
        return preferredLanguage;
    }

    public String getSpecialInstructions() {
        return specialInstructions;
    }

    public String getSupportingDocumentNames() {
        return supportingDocumentNames;
    }

    public UUID getWellnessCategoryId() { return wellnessCategoryId; }
    public UUID getWellnessSubcategoryId() { return wellnessSubcategoryId; }
    public UUID getWellnessProgramId() { return wellnessProgramId; }

    public String getTimezone() {
        return timezone;
    }

    public SessionType getSessionType() {
        return sessionType;
    }

    public OffsetDateTime getRequestedStartAt() {
        return requestedStartAt;
    }

    public OffsetDateTime getScheduledStartAt() {
        return scheduledStartAt;
    }

    public OffsetDateTime getScheduledEndAt() {
        return scheduledEndAt;
    }

    public UUID getHealerId() {
        return healerId;
    }

    public UUID getCaseEpisodeId() {
        return caseEpisodeId;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getBookingReference() {
        return bookingReference;
    }

    public void setStatus(AppointmentStatus status) {
        this.status = status;
    }

    public void setScheduledStartAt(OffsetDateTime scheduledStartAt) {
        this.scheduledStartAt = scheduledStartAt;
    }

    public void setScheduledEndAt(OffsetDateTime scheduledEndAt) {
        this.scheduledEndAt = scheduledEndAt;
    }

    public void setHealerId(UUID healerId) {
        this.healerId = healerId;
    }

    public void setCaseEpisodeId(UUID caseEpisodeId) {
        this.caseEpisodeId = caseEpisodeId;
    }
}
