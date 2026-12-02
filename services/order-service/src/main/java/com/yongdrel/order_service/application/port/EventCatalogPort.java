package com.yongdrel.order_service.application.port;

import java.util.UUID;

public interface EventCatalogPort {
    EventDetails event(UUID eventId);

    record EventDetails(UUID eventId, UUID tenantId, String title) {}
}
