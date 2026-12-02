package com.yongdrel.notification.adapter.in.messaging;

import com.yongdrel.notification.adapter.in.messaging.event.DrawScheduledEvent;
import com.yongdrel.notification.adapter.out.directory.PlatformDirectory;
import com.yongdrel.notification.application.service.NotificationApplicationService;
import com.yongdrel.notification.domain.model.NotificationChannel;
import com.yongdrel.notification.domain.model.NotificationTemplate;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DrawNotificationListenerTest {
    private final NotificationApplicationService notifications = mock(NotificationApplicationService.class);
    private final PlatformDirectory directory = mock(PlatformDirectory.class);
    private final DrawNotificationListener listener =
            new DrawNotificationListener(notifications, directory, "http://localhost:3000/");

    @Test
    void emailsEachTicketHolderOnceAndKeepsGoingAfterAFailure() {
        UUID eventId = UUID.randomUUID(), failing = UUID.randomUUID(), student = UUID.randomUUID();
        when(directory.event(eventId)).thenReturn(new PlatformDirectory.EventSummary(eventId, "Spring Raffle", "org"));
        when(notifications.processNotification(eq(failing), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("smtp down"));

        listener.handle(new DrawScheduledEvent(UUID.randomUUID(), eventId,
                Instant.parse("2026-12-05T04:30:00Z"), List.of(failing, student, student)));

        verify(notifications).processNotification(eq(failing), eq(NotificationTemplate.LOTTERY_DRAW_ANNOUNCEMENT),
                any(), eq(NotificationChannel.EMAIL), any());
        verify(notifications, times(1)).processNotification(eq(student), eq(NotificationTemplate.LOTTERY_DRAW_ANNOUNCEMENT),
                any(), eq(NotificationChannel.EMAIL), argThat(variables ->
                        "Spring Raffle".equals(variables.get("eventName"))
                                && "5 Dec 2026, 10:30 AM (Bhutan time)".equals(variables.get("drawTime"))
                                && "http://localhost:3000/student/results".equals(variables.get("resultsUrl"))));
    }
}
