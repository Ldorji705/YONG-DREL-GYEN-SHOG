package com.yongdrel.authservice.organizer.domain;

import java.time.Instant;
import java.util.UUID;

public record OrganizerReviewAudit(
        UUID id,
        UUID applicationId,
        UUID actorId,
        OrganizerApplicationStatus decision,
        String rejectionReason,
        Instant occurredAt
) {
}
