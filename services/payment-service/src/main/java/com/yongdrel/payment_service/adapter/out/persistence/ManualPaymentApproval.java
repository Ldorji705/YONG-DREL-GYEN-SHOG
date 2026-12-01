package com.yongdrel.payment_service.adapter.out.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "manual_payment_approval")
public class ManualPaymentApproval {
    @Id private UUID paymentId;
    private UUID orderId;
    private UUID proofId;
    private UUID buyerId;
    private UUID tenantId;
    private UUID organizerId;
    private String verificationMethod;
    private Instant attestedAt;

    protected ManualPaymentApproval() {}

    public ManualPaymentApproval(PaymentEntity payment, UUID organizerId) {
        paymentId = payment.getId();
        orderId = payment.getOrderId();
        proofId = payment.getPaymentProofId();
        buyerId = payment.getUserId();
        tenantId = payment.getTenantId();
        this.organizerId = organizerId;
        verificationMethod = "MANUALLY_VERIFIED";
        attestedAt = Instant.now();
    }

    public boolean matches(PaymentEntity payment, UUID organizer) {
        return paymentId.equals(payment.getId()) && orderId.equals(payment.getOrderId())
                && proofId.equals(payment.getPaymentProofId()) && buyerId.equals(payment.getUserId())
                && tenantId.equals(payment.getTenantId()) && organizerId.equals(organizer);
    }
}
