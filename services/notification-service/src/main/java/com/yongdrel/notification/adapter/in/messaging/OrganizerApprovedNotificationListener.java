package com.yongdrel.notification.adapter.in.messaging;

import com.yongdrel.notification.adapter.in.messaging.event.OrganizerApprovedEvent;
import com.yongdrel.notification.application.service.NotificationApplicationService;
import com.yongdrel.notification.config.NotificationRabbitMQConfig;
import com.yongdrel.notification.domain.model.NotificationChannel;
import com.yongdrel.notification.domain.model.NotificationTemplate;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Objects;

@Component
public class OrganizerApprovedNotificationListener {
    private final NotificationApplicationService notifications;

    public OrganizerApprovedNotificationListener(NotificationApplicationService notifications) {
        this.notifications = notifications;
    }

    @RabbitListener(
            queues = NotificationRabbitMQConfig.ORGANIZER_APPROVED_QUEUE,
            containerFactory = "organizerApprovedListenerContainerFactory"
    )
    public void handle(OrganizerApprovedEvent event) {
        Objects.requireNonNull(event, "Organizer-approved event is required");
        Objects.requireNonNull(event.eventId(), "Event ID is required");
        Objects.requireNonNull(event.organizerId(), "Organizer ID is required");
        Objects.requireNonNull(event.fullName(), "Organizer name is required");
        Objects.requireNonNull(event.organizationName(), "Organization name is required");

        notifications.processNotification(
                event.organizerId(),
                NotificationTemplate.ORGANIZER_APPROVED,
                event.eventId(),
                NotificationChannel.EMAIL,
                Map.of(
                        "recipientName", event.fullName(),
                        "organizationName", event.organizationName()
                )
        );
    }
}
