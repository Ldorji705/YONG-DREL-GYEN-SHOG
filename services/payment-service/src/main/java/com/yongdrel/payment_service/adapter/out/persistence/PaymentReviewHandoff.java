package com.yongdrel.payment_service.adapter.out.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_review_handoff")
public class PaymentReviewHandoff {
    public enum Status { PENDING, LEASED, DELIVERED, FAILED }

    @Id private UUID paymentId;
    private UUID orderId;
    private UUID proofId;
    private UUID buyerId;
    private UUID tenantId;
    @Enumerated(EnumType.STRING)
    private Status status;
    private Instant dueAt;
    private UUID leaseToken;
    private int failures;
    private String failureCode;

    protected PaymentReviewHandoff() {}

    public PaymentReviewHandoff(PaymentEntity payment, UUID proofId, Instant now) {
        paymentId = payment.getId();
        orderId = payment.getOrderId();
        this.proofId = proofId;
        buyerId = payment.getUserId();
        tenantId = payment.getTenantId();
        status = Status.PENDING;
        dueAt = now;
    }

    public Identifiers identifiers() {
        return new Identifiers(orderId, paymentId, proofId, buyerId, tenantId);
    }

    public boolean readable() {
        return status != Status.FAILED;
    }

    public UUID claim(Instant expiresAt) {
        status = Status.LEASED;
        leaseToken = UUID.randomUUID();
        dueAt = expiresAt;
        return leaseToken;
    }

    public boolean heldBy(UUID token) {
        return status == Status.LEASED && token.equals(leaseToken);
    }

    public boolean isDelivered() {
        return status == Status.DELIVERED;
    }

    public void delivered() {
        status = Status.DELIVERED;
        leaseToken = null;
        failureCode = null;
    }

    public void failed(String code, boolean retryable, Instant now, int maxFailures) {
        failures++;
        failureCode = code;
        leaseToken = null;
        if (retryable && failures < maxFailures) {
            status = Status.PENDING;
            dueAt = now.plusSeconds(Math.min(300, 5L << (failures - 1)));
        } else {
            status = Status.FAILED;
        }
    }

    public record Identifiers(UUID orderId, UUID paymentId, UUID proofId, UUID buyerId, UUID tenantId) {}
}
