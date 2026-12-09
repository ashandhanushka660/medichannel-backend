package com.medichannel.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.medichannel.enums.RefundRequestStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "refund_requests")
public class RefundRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "appointment_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_refund_requests_appointment")
    )
    private Appointment appointment;

    @Column(name = "amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RefundRequestStatus status = RefundRequestStatus.PENDING;

    @Column(name = "reason", nullable = false, length = 120)
    private String reason;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "processed_by",
        foreignKey = @ForeignKey(name = "fk_refund_requests_processed_by")
    )
    private User processedBy;

    protected RefundRequest() {
    }

    public RefundRequest(Appointment appointment, BigDecimal amount, String reason) {
        if (appointment == null) {
            throw new IllegalArgumentException("Refund appointment is required.");
        }
        updateAmount(amount, reason);
        this.appointment = appointment;
    }

    public void updateAmount(BigDecimal amount, String reason) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Refund amount must be positive.");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Refund reason is required.");
        }
        if (status != RefundRequestStatus.PENDING) {
            throw new IllegalStateException("Only a pending refund can be updated.");
        }
        this.amount = amount;
        this.reason = reason.trim();
    }

    public void markCompleted(User actor, Instant processedAt) {
        if (status != RefundRequestStatus.PENDING) {
            throw new IllegalStateException("Only a pending refund can be completed.");
        }
        if (actor == null || processedAt == null) {
            throw new IllegalArgumentException("Refund processor and time are required.");
        }
        this.status = RefundRequestStatus.COMPLETED;
        this.processedBy = actor;
        this.processedAt = processedAt;
    }

    @PrePersist
    protected void onCreate() {
        if (requestedAt == null) {
            requestedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public Appointment getAppointment() {
        return appointment;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public RefundRequestStatus getStatus() {
        return status;
    }

    public String getReason() {
        return reason;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
