package com.yongdrel.payment_proof_service.application.port;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.UUID;

public interface OrderOwnershipPort {
    OrderDetails find(UUID orderId);

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OrderDetails(UUID orderId, UUID userId, UUID tenantId, String status) {}
}
