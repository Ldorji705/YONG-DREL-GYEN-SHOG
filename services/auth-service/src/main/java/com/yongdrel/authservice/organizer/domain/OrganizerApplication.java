package com.yongdrel.authservice.organizer.domain;

import java.time.Instant;
import java.util.UUID;

public record OrganizerApplication(
        UUID id,
        String email,
        String fullName,
        String organizationName,
        String organizationType,
        String contactNumber,
        String organizationDescription,
        OrganizerApplicationStatus status,
        Instant submittedAt,
        Instant reviewedAt,
        UUID reviewedBy,
        String rejectionReason
) {
    public OrganizerApplication reviewed(
            OrganizerApplicationStatus decision,
            UUID reviewerId,
            Instant at,
            String reason
    ) {
        return new OrganizerApplication(
                id, email, fullName, organizationName, organizationType,
                contactNumber, organizationDescription, decision, submittedAt,
                at, reviewerId, reason
        );
    }
}
