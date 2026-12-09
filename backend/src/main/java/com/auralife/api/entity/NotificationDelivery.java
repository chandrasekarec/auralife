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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_deliveries")
public class NotificationDelivery {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id")
    private Appointment appointment;

    @Column(nullable = false, length = 16)
    private String channel;

    @Column(name = "event_type", nullable = false, length = 32)
    private String eventType;

    @Column(nullable = false, length = 254)
    private String recipient;

    @Column(length = 255)
    private String subject;

    @Column(name = "text_body", columnDefinition = "text")
    private String textBody;

    @Column(name = "html_body", columnDefinition = "text")
    private String htmlBody;

    @Column(nullable = false, length = 20)
    private String status = "QUEUED";

    @Column(name = "provider_message_id")
    private String providerMessageId;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts = 5;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt = Instant.now();

    @Column(name = "last_error", columnDefinition = "text")
    private String lastError;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 160)
    private String idempotencyKey;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationDelivery() {}

    public NotificationDelivery(Appointment appointment, String channel, String eventType, String recipient,
                                String subject, String textBody, String htmlBody, String idempotencyKey) {
        this.appointment = appointment;
        this.channel = channel;
        this.eventType = eventType;
        this.recipient = recipient;
        this.subject = subject;
        this.textBody = textBody;
        this.htmlBody = htmlBody;
        this.idempotencyKey = idempotencyKey;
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

    public UUID getId() { return id; }
    public Appointment getAppointment() { return appointment; }
    public String getChannel() { return channel; }
    public String getEventType() { return eventType; }
    public String getRecipient() { return recipient; }
    public String getSubject() { return subject; }
    public String getTextBody() { return textBody; }
    public String getHtmlBody() { return htmlBody; }
    public String getStatus() { return status; }
    public String getProviderMessageId() { return providerMessageId; }
    public int getAttempts() { return attempts; }
    public int getMaxAttempts() { return maxAttempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public String getLastError() { return lastError; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getSentAt() { return sentAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void markSent(String providerMessageId) {
        status = "SENT";
        this.providerMessageId = providerMessageId;
        sentAt = Instant.now();
        lastError = null;
    }

    public void markSkipped(String reason) {
        status = "SKIPPED";
        lastError = reason;
    }

    public void markFailure(String error) {
        attempts++;
        lastError = error == null ? "Unknown delivery failure" : error.substring(0, Math.min(error.length(), 4000));
        status = attempts >= maxAttempts ? "FAILED" : "QUEUED";
        nextAttemptAt = Instant.now().plusSeconds(Math.min(3600L, 60L * (1L << Math.max(0, attempts - 1))));
    }

    public void resetForRetry() {
        status = "QUEUED";
        attempts = 0;
        lastError = null;
        nextAttemptAt = Instant.now();
    }
}
