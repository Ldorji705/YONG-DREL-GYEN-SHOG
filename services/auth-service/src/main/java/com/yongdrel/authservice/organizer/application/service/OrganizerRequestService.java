package com.yongdrel.authservice.organizer.application.service;

import com.yongdrel.authservice.organizer.application.port.in.OrganizerRequestUseCase;
import com.yongdrel.authservice.organizer.application.port.out.OrganizerApplicationStore;
import com.yongdrel.authservice.organizer.application.port.out.OrganizerApprovalOutboxStore;
import com.yongdrel.authservice.organizer.application.port.out.OrganizerReviewAuditStore;
import com.yongdrel.authservice.organizer.application.port.out.OrganizerRolePort;
import com.yongdrel.authservice.organizer.domain.OrganizerApplication;
import com.yongdrel.authservice.organizer.domain.OrganizerApplicationStatus;
import com.yongdrel.authservice.organizer.domain.OrganizerApprovedEvent;
import com.yongdrel.authservice.organizer.domain.OrganizerReviewAudit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class OrganizerRequestService implements OrganizerRequestUseCase {
    private final OrganizerApplicationStore applications;
    private final OrganizerReviewAuditStore audits;
    private final OrganizerApprovalOutboxStore outbox;
    private final OrganizerRolePort organizerRoles;

    public OrganizerRequestService(
            OrganizerApplicationStore applications,
            OrganizerReviewAuditStore audits,
            OrganizerApprovalOutboxStore outbox,
            OrganizerRolePort organizerRoles
    ) {
        this.applications = applications;
        this.audits = audits;
        this.outbox = outbox;
        this.organizerRoles = organizerRoles;
    }

    @Override
    @Transactional(readOnly = true)
    public RequestPage list(
            OrganizerApplicationStatus status,
            String email,
            int page,
            int size
    ) {
        if (status == null || page < 0 || page > 100_000 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page request");
        }
        String filter = email == null || email.isBlank()
                ? null
                : email.trim().toLowerCase(Locale.ROOT);
        if (filter != null && filter.length() > 254) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email filter is too long");
        }
        long total = applications.count(status, filter);
        int pages = (int) Math.ceil((double) total / size);
        var items = applications.findPage(status, filter, size, Math.multiplyExact(page, size));
        return new RequestPage(items, page, size, total, pages, page + 1 < pages);
    }

    @Override
    @Transactional
    public OrganizerApplication approve(UUID id, UUID actorId) {
        OrganizerApplication application = getForDecision(id, actorId);
        if (application.status() == OrganizerApplicationStatus.APPROVED) {
            return application;
        }
        if (application.status() != OrganizerApplicationStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Rejected applications cannot be approved without reopening"
            );
        }

        UUID organizerId = organizerRoles.promoteApplicant(application.email());
        Instant now = Instant.now();
        OrganizerApplication approved = application.reviewed(
                OrganizerApplicationStatus.APPROVED, actorId, now, null);
        applications.save(approved);
        audits.append(new OrganizerReviewAudit(
                UUID.randomUUID(), id, actorId,
                OrganizerApplicationStatus.APPROVED, null, now
        ));
        outbox.enqueue(new OrganizerApprovedEvent(
                UUID.randomUUID(), id, organizerId, application.email(),
                application.fullName(), application.organizationName(), now
        ));
        return approved;
    }

    @Override
    @Transactional
    public OrganizerApplication reject(UUID id, UUID actorId, String reason) {
        OrganizerApplication application = getForDecision(id, actorId);
        if (application.status() == OrganizerApplicationStatus.REJECTED) {
            return application;
        }
        if (application.status() != OrganizerApplicationStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Approved applications cannot be rejected");
        }
        String normalizedReason = reason == null || reason.isBlank() ? null : reason.trim();
        if (normalizedReason != null && normalizedReason.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rejection reason is too long");
        }

        Instant now = Instant.now();
        OrganizerApplication rejected = application.reviewed(
                OrganizerApplicationStatus.REJECTED, actorId, now, normalizedReason);
        applications.save(rejected);
        audits.append(new OrganizerReviewAudit(
                UUID.randomUUID(), id, actorId,
                OrganizerApplicationStatus.REJECTED, normalizedReason, now
        ));
        return rejected;
    }

    private OrganizerApplication getForDecision(UUID id, UUID actorId) {
        if (id == null || actorId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request and reviewer are required");
        }
        return applications.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Organizer request not found"));
    }
}
