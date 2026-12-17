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

    @Column(name = "failure_category", length = 40)
    private String failureCategory;

    @Column(length = 80)
    private String provider;

    @Column(name = "provider_response_status", length = 80)
    private String providerResponseStatus;

    @Column(name = "provider_response_category", length = 40)
    private String providerResponseCategory;

    @Column(name = "provider_error_code", length = 80)
    private String providerErrorCode;

    @Column(name = "retry_status", length = 24)
    private String retryStatus;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 160)
    private String idempotencyKey;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "next_retry_at")
    private Instant nextRetryAt;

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
    public String getFailureCategory() { return failureCategory; }
    public String getProvider() { return provider; }
    public String getProviderResponseStatus() { return providerResponseStatus; }
    public String getProviderResponseCategory() { return providerResponseCategory; }
    public String getProviderErrorCode() { return providerErrorCode; }
    public String getRetryStatus() { return retryStatus; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getSentAt() { return sentAt; }
    public Instant getScheduledAt() { return scheduledAt; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public Instant getReadAt() { return readAt; }
    public Instant getCancelledAt() { return cancelledAt; }
    public Instant getLastAttemptAt() { return lastAttemptAt; }
    public Instant getNextRetryAt() { return nextRetryAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void markProcessing() {
        if (!"PROCESSING".equals(status)) attempts++;
        status = "PROCESSING";
        lastAttemptAt = Instant.now();
    }

    public void markProvider(String provider) {
        this.provider = provider;
    }

    public void markSent(String providerMessageId) {
        markSent(providerMessageId, "ACCEPTED", "SUCCESS");
    }

    public void markSent(String providerMessageId, String providerResponseStatus,
                         String providerResponseCategory) {
        status = "SENT";
        this.providerMessageId = providerMessageId;
        sentAt = Instant.now();
        lastError = null;
        failureCategory = null;
        providerErrorCode = null;
        this.providerResponseStatus = providerResponseStatus;
        this.providerResponseCategory = providerResponseCategory;
        retryStatus = null;
    }

    public void markDelivered(String providerMessageId) {
        status = "DELIVERED";
        this.providerMessageId = providerMessageId;
        deliveredAt = Instant.now();
        providerResponseStatus = "DELIVERED";
        providerResponseCategory = "SUCCESS";
        retryStatus = null;
    }

    public void markRead(String providerMessageId) {
        status = "READ";
        this.providerMessageId = providerMessageId;
        readAt = Instant.now();
        providerResponseStatus = "READ";
        providerResponseCategory = "SUCCESS";
        retryStatus = null;
    }

    public void markSkipped(String reason) {
        status = "SKIPPED";
        lastError = reason;
        failureCategory = "SKIPPED";
        retryStatus = null;
    }

    public void markCancelled(String reason) {
        status = "CANCELLED";
        lastError = reason;
        failureCategory = "CANCELLED";
        cancelledAt = Instant.now();
        retryStatus = null;
    }

    public void markExpired(String reason) {
        status = "EXPIRED";
        lastError = reason;
        failureCategory = "EXPIRED";
        retryStatus = null;
    }

    public void markFailure(String error) {
        markFailure(error, "UNKNOWN_ERROR", null);
    }

    public void markFailure(String error, String failureCategory,
                            String providerErrorCode) {
        if (!"PROCESSING".equals(status)) attempts++;
        lastError = error == null ? "Unknown delivery failure" : error.substring(0, Math.min(error.length(), 4000));
        this.failureCategory = failureCategory == null ? "UNKNOWN_ERROR" : failureCategory;
        this.providerErrorCode = providerErrorCode;
        providerResponseStatus = "FAILED";
        providerResponseCategory = "ERROR";
        status = attempts >= maxAttempts ? "FAILED" : "RETRY_PENDING";
        retryStatus = attempts >= maxAttempts ? "EXHAUSTED" : "PENDING";
        nextAttemptAt = Instant.now().plusSeconds(Math.min(3600L,
            60L * (1L << Math.max(0, attempts - 1))));
        nextRetryAt = status.equals("FAILED") ? null : nextAttemptAt;
    }

    public void resetForRetry() {
        status = "QUEUED";
        attempts = 0;
        lastError = null;
        failureCategory = null;
        providerErrorCode = null;
        retryStatus = "PENDING";
        nextAttemptAt = Instant.now();
        nextRetryAt = nextAttemptAt;
    }
}
