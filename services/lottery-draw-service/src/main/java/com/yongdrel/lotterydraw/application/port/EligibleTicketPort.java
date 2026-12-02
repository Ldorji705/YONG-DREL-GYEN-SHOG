package com.yongdrel.lotterydraw.application.port;

import java.util.List;
import java.util.UUID;

public interface EligibleTicketPort {
    List<EligibleTicket> getEligibleTickets(UUID eventId);
    List<UUID> getUserEventIds(UUID userId);
    void updateDrawMetadata(DrawMetadata metadata);

    /** Printed ticket numbers by ticket ID. Best effort: missing numbers are simply absent. */
    default java.util.Map<UUID, String> getTicketNumbers(java.util.Collection<UUID> ticketIds) {
        return java.util.Map.of();
    }

    record EligibleTicket(UUID ticketId, UUID userId) {}
    record DrawMetadata(UUID eventId, UUID drawId, java.time.Instant drawDate, String status) {}
}
