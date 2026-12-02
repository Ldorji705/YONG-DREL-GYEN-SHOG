package com.yongdrel.authservice.organizer.application.port.in;

import com.yongdrel.authservice.organizer.domain.OrganizerApplication;
import com.yongdrel.authservice.organizer.domain.OrganizerApplicationStatus;

import java.util.List;
import java.util.UUID;

public interface OrganizerRequestUseCase {
    RequestPage list(
            OrganizerApplicationStatus status,
            String email,
            int page,
            int size
    );

    OrganizerApplication approve(UUID id, UUID actorId);

    OrganizerApplication reject(UUID id, UUID actorId, String reason);

    record RequestPage(
            List<OrganizerApplication> items,
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean hasNext
    ) {
    }
}
