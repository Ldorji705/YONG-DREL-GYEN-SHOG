package com.yongdrel.order_service.application.port;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public interface TicketInventoryPort {
    Reservation reservationForBuyer(UUID reservationId, UUID buyerId);

    void release(UUID reservationId, UUID tenantId);

    record Reservation(UUID reservationId, UUID eventId, UUID tenantId, UUID buyerId, int quantity,
                       BigDecimal amount, String currency, String status, Instant expiresAt) {}
}
