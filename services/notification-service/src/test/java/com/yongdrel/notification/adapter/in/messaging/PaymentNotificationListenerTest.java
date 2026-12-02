package com.yongdrel.notification.adapter.in.messaging;

import com.yongdrel.notification.adapter.in.messaging.event.PaymentNotificationEvent;
import com.yongdrel.notification.adapter.out.directory.PlatformDirectory;
import com.yongdrel.notification.application.service.NotificationApplicationService;
import com.yongdrel.notification.domain.model.NotificationChannel;
import com.yongdrel.notification.domain.model.NotificationTemplate;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentNotificationListenerTest {
    private final NotificationApplicationService service = mock(NotificationApplicationService.class);
    private final PlatformDirectory directory = mock(PlatformDirectory.class);
    private final PaymentNotificationListener listener = new PaymentNotificationListener(service, directory, "http://localhost:3000/");
    private final UUID organizer = UUID.randomUUID();
    private final UUID buyer = UUID.randomUUID();
    private final UUID lottery = UUID.randomUUID();
    private final UUID order = UUID.randomUUID();

    private PaymentNotificationEvent event(String type, String reason) {
        when(directory.event(lottery)).thenReturn(new PlatformDirectory.EventSummary(lottery, "119th National Day", organizer.toString()));
        return new PaymentNotificationEvent(UUID.randomUUID(), type, UUID.randomUUID(), order, lottery, buyer, 5,
                new BigDecimal("150"), "BTN", reason, Instant.now());
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> sent(UUID recipient, NotificationTemplate template) {
        ArgumentCaptor<Map<String, String>> variables = ArgumentCaptor.forClass(Map.class);
        verify(service).processNotification(eq(recipient), eq(template), any(), eq(NotificationChannel.EMAIL), variables.capture());
        return variables.getValue();
    }

    @Test
    void proofUploadEmailsTheOrganizerWithAReviewLink() {
        listener.handle(event("PROOF_SUBMITTED", null));
        var variables = sent(organizer, NotificationTemplate.PAYMENT_REVIEW_REQUESTED);
        assertEquals("http://localhost:3000/organizer/payments/" + order, variables.get("reviewUrl"));
        assertEquals("119th National Day", variables.get("eventName"));
        assertEquals("BTN 150.00", variables.get("amount"));
        assertEquals("Organizer", variables.get("recipientName"));
    }

    @Test
    void approvalEmailsTheStudent() {
        listener.handle(event("APPROVED", null));
        assertEquals("http://localhost:3000/student/tickets", sent(buyer, NotificationTemplate.PAYMENT_APPROVED).get("ticketsUrl"));
    }

    @Test
    void rejectionEmailsTheStudentWithTheReason() {
        listener.handle(event("REJECTED", "Amount did not arrive"));
        assertEquals("Amount did not arrive", sent(buyer, NotificationTemplate.PAYMENT_REJECTED).get("reason"));
    }

    @Test
    void unknownTypesAreRejectedSoTheyDeadLetter() {
        assertThrows(IllegalArgumentException.class, () -> listener.handle(event("SOMETHING_ELSE", null)));
        verifyNoInteractions(service);
    }
}
