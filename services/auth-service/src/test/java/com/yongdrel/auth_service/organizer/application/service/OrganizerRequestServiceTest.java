package com.yongdrel.authservice.organizer.application.service;

import com.yongdrel.authservice.organizer.application.port.out.OrganizerApplicationStore;
import com.yongdrel.authservice.organizer.application.port.out.OrganizerApprovalOutboxStore;
import com.yongdrel.authservice.organizer.application.port.out.OrganizerReviewAuditStore;
import com.yongdrel.authservice.organizer.application.port.out.OrganizerRolePort;
import com.yongdrel.authservice.organizer.domain.OrganizerApplication;
import com.yongdrel.authservice.organizer.domain.OrganizerApplicationStatus;
import com.yongdrel.authservice.organizer.domain.OrganizerApprovedEvent;
import com.yongdrel.authservice.organizer.domain.OrganizerReviewAudit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrganizerRequestServiceTest {
    private static final UUID REQUEST_ID = UUID.randomUUID();
    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID ORGANIZER_ID = UUID.randomUUID();
    private static final String EMAIL = "organizer@example.test";

    @Mock OrganizerApplicationStore applications;
    @Mock OrganizerReviewAuditStore audits;
    @Mock OrganizerApprovalOutboxStore outbox;
    @Mock OrganizerRolePort roles;

    @Test
    void approvalPromotesOnceAuditsAndEnqueuesNotification() {
        OrganizerApplication pending = application(OrganizerApplicationStatus.PENDING);
        OrganizerApplication approved = pending.reviewed(
                OrganizerApplicationStatus.APPROVED, ADMIN_ID, Instant.now(), null);
        when(applications.findByIdForUpdate(REQUEST_ID))
                .thenReturn(Optional.of(pending), Optional.of(approved));
        when(roles.promoteApplicant(EMAIL)).thenReturn(ORGANIZER_ID);
        OrganizerRequestService service = service();

        assertEquals(OrganizerApplicationStatus.APPROVED,
                service.approve(REQUEST_ID, ADMIN_ID).status());
        assertEquals(OrganizerApplicationStatus.APPROVED,
                service.approve(REQUEST_ID, ADMIN_ID).status());

        verify(roles, times(1)).promoteApplicant(EMAIL);
        verify(applications, times(1)).save(any());
        verify(audits, times(1)).append(any());
        ArgumentCaptor<OrganizerApprovedEvent> event =
                ArgumentCaptor.forClass(OrganizerApprovedEvent.class);
        verify(outbox).enqueue(event.capture());
        assertEquals(ORGANIZER_ID, event.getValue().organizerId());
        assertEquals(REQUEST_ID, event.getValue().applicationId());
    }

    @Test
    void rejectedRequestCannotBeApproved() {
        when(applications.findByIdForUpdate(REQUEST_ID))
                .thenReturn(Optional.of(application(OrganizerApplicationStatus.REJECTED)));
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service().approve(REQUEST_ID, ADMIN_ID));

        assertEquals(409, exception.getStatusCode().value());
        verifyNoInteractions(roles, audits, outbox);
    }

    @Test
    void rejectionStoresReasonWithoutPromotingOrPublishing() {
        when(applications.findByIdForUpdate(REQUEST_ID))
                .thenReturn(Optional.of(application(OrganizerApplicationStatus.PENDING)));
        OrganizerApplication rejected = service().reject(REQUEST_ID, ADMIN_ID, "Incomplete details");

        assertEquals(OrganizerApplicationStatus.REJECTED, rejected.status());
        assertEquals("Incomplete details", rejected.rejectionReason());
        verify(applications).save(rejected);
        ArgumentCaptor<OrganizerReviewAudit> audit = ArgumentCaptor.forClass(OrganizerReviewAudit.class);
        verify(audits).append(audit.capture());
        assertEquals(ADMIN_ID, audit.getValue().actorId());
        assertEquals("Incomplete details", audit.getValue().rejectionReason());
        verifyNoInteractions(roles, outbox);
    }

    private OrganizerRequestService service() {
        return new OrganizerRequestService(applications, audits, outbox, roles);
    }

    private static OrganizerApplication application(OrganizerApplicationStatus status) {
        return new OrganizerApplication(
                REQUEST_ID, EMAIL, "Test Organizer", "Test Organization", "Club",
                "00000000", "", status, Instant.parse("2025-01-01T00:00:00Z"),
                null, null, null
        );
    }
}
