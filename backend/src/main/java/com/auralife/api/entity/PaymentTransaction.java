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
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "payment_transactions")
public class PaymentTransaction {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false)
    private Payment payment;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.CHAR)
    @Column(nullable = false, length = 3, columnDefinition = "char(3)")
    private String currency;

    @Column(name = "transaction_reference", length = 160)
    private String transactionReference;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "recorded_by")
    private UUID recordedBy;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private OffsetDateTime recordedAt;

    protected PaymentTransaction() {
    }

    public PaymentTransaction(
        Payment payment,
        BigDecimal amount,
        String currency,
        String transactionReference,
        String status,
        UUID recordedBy
    ) {
        this.payment = payment;
        this.amount = amount;
        this.currency = currency;
        this.transactionReference = transactionReference;
        this.status = status;
        this.recordedBy = recordedBy;
    }

    @PrePersist
    void onCreate() {
        recordedAt = OffsetDateTime.now();
    }
}
