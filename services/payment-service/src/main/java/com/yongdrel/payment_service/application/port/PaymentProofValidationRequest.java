package com.yongdrel.payment_service.application.port;

import java.util.UUID;

public record PaymentProofValidationRequest(
        UUID paymentId,
        UUID orderId,
        UUID studentId,
        UUID paymentProofId,
        UUID tenantId,
        boolean requireAccepted
) {
    public PaymentProofValidationRequest(UUID paymentId, UUID orderId, UUID studentId, UUID paymentProofId) {
        this(paymentId, orderId, studentId, paymentProofId, null, false);
    }
    public PaymentProofValidationRequest(UUID paymentId, UUID orderId, UUID studentId, UUID paymentProofId,
            UUID tenantId) {
        this(paymentId, orderId, studentId, paymentProofId, tenantId, false);
    }
}
