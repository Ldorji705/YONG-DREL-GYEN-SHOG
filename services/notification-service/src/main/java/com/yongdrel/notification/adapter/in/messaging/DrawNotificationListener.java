package com.yongdrel.notification.adapter.in.messaging;

import com.yongdrel.notification.adapter.in.messaging.event.DrawScheduledEvent;
import com.yongdrel.notification.adapter.out.directory.PlatformDirectory;
import com.yongdrel.notification.application.service.NotificationApplicationService;
import com.yongdrel.notification.config.NotificationRabbitMQConfig;
import com.yongdrel.notification.domain.model.NotificationChannel;
import com.yongdrel.notification.domain.model.NotificationTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Draw scheduled -> email every student holding a ticket for the event. */
@Component
public class DrawNotificationListener {
    private static final Logger log = LoggerFactory.getLogger(DrawNotificationListener.class);
    private static final DateTimeFormatter BHUTAN_TIME =
            DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a").withZone(ZoneId.of("Asia/Thimphu"));

    private final NotificationApplicationService notifications;
    private final PlatformDirectory directory;
    private final String publicUrl;

    public DrawNotificationListener(NotificationApplicationService notifications, PlatformDirectory directory,
            @Value("${app.public-url:http://localhost:3000}") String publicUrl) {
        this.notifications = notifications;
        this.directory = directory;
        this.publicUrl = publicUrl.replaceAll("/+$", "");
    }

    @RabbitListener(queues = NotificationRabbitMQConfig.DRAW_QUEUE)
    public void handle(DrawScheduledEvent event) {
        Objects.requireNonNull(event, "Draw notification is required");
        Objects.requireNonNull(event.drawId(), "Draw ID is required");
        Objects.requireNonNull(event.eventId(), "Lottery event ID is required");
        if (event.recipientIds() == null || event.recipientIds().isEmpty()) return;

        var lottery = directory.event(event.eventId());
        String eventName = lottery.title() == null || lottery.title().isBlank() ? "your lottery" : lottery.title();
        Map<String, String> variables = Map.of(
                "recipientName", "Student",
                "eventName", eventName,
                "drawTime", event.scheduledAt() == null ? "a time set by the organizer"
                        : BHUTAN_TIME.format(event.scheduledAt()) + " (Bhutan time)",
                "resultsUrl", publicUrl + "/student/results");

        // One email per student; a failure for one student must not block (or endlessly retry) the others.
        for (UUID recipient : new LinkedHashSet<>(event.recipientIds())) {
            if (recipient == null) continue;
            UUID notificationId = UUID.nameUUIDFromBytes(("DRAW_SCHEDULED:" + event.drawId() + ":" + recipient)
                    .getBytes(StandardCharsets.UTF_8));
            try {
                notifications.processNotification(recipient, NotificationTemplate.LOTTERY_DRAW_ANNOUNCEMENT,
                        notificationId, NotificationChannel.EMAIL, variables);
            } catch (RuntimeException exception) {
                log.warn("Draw {} announcement could not be sent to {}", event.drawId(), recipient, exception);
            }
        }
    }
}
