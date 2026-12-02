package com.yongdrel.notification.adapter.in.messaging;

import com.yongdrel.notification.adapter.in.messaging.event.OrganizerApprovedEvent;
import com.yongdrel.notification.application.service.NotificationApplicationService;
import com.yongdrel.notification.domain.model.NotificationChannel;
import com.yongdrel.notification.domain.model.NotificationTemplate;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.*;

class OrganizerApprovedNotificationListenerTest {
    @Test
    void usesStableEventIdAndOrganizerIdentityForNotification() {
        NotificationApplicationService service = mock(NotificationApplicationService.class);
        OrganizerApprovedNotificationListener listener = new OrganizerApprovedNotificationListener(service);
        UUID eventId = UUID.randomUUID();
        UUID organizerId = UUID.randomUUID();

        listener.handle(new OrganizerApprovedEvent(
                eventId, UUID.randomUUID(), organizerId, "organizer@example.test",
                "Organizer Name", "CST Club", Instant.now()));

        verify(service).processNotification(
                eq(organizerId),
                eq(NotificationTemplate.ORGANIZER_APPROVED),
                eq(eventId),
                eq(NotificationChannel.EMAIL),
                argThat(variables -> variables.get("recipientName").equals("Organizer Name")
                        && variables.get("organizationName").equals("CST Club"))
        );
    }
}
