package com.yongdrel.authservice.organizer.domain;

import java.time.Instant;
import java.util.UUID;

public record OrganizerApprovedEvent(
        UUID eventId,
        UUID applicationId,
        UUID organizerId,
        String email,
        String fullName,
        String organizationName,
        Instant approvedAt
) {
}
