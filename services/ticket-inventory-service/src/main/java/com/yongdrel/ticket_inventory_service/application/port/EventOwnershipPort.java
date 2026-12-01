package com.yongdrel.ticket_inventory_service.application.port;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

public interface EventOwnershipPort {
    Optional<EventInfo> find(UUID eventId);

    record EventInfo(UUID id, String status, LocalDateTime endDate, UUID tenantId, LocalDateTime startDate,
            BigDecimal ticketPrice, String currency) {}
}
