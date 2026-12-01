package com.yongdrel.lotterydraw.application.port;

import java.util.List;
import java.util.UUID;

public interface EligibleTicketPort {
    List<EligibleTicket> getEligibleTickets(UUID eventId);

    record EligibleTicket(UUID ticketId, UUID userId) {}
}
