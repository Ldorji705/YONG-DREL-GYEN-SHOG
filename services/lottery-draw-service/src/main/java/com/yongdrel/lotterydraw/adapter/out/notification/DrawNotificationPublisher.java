package com.yongdrel.lotterydraw.adapter.out.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Tells ticket holders that a draw has been scheduled. Email is best effort: a publishing failure is
 * logged and never fails scheduling.
 */
@Component
public class DrawNotificationPublisher {
    public static final String EXCHANGE = "yongdrel.notification.exchange";
    public static final String SCHEDULED_ROUTING_KEY = "draw.scheduled";
    private static final Logger log = LoggerFactory.getLogger(DrawNotificationPublisher.class);

    public record DrawScheduledNotification(UUID drawId, UUID eventId, Instant scheduledAt, List<UUID> recipientIds) {}

    private final RabbitTemplate rabbit;
    private final JsonMapper json = JsonMapper.builder().build();
    private final boolean enabled;

    public DrawNotificationPublisher(RabbitTemplate rabbit,
            @Value("${app.notifications.publisher.enabled:true}") boolean enabled) {
        this.rabbit = rabbit;
        this.enabled = enabled;
    }

    public void drawScheduled(UUID drawId, UUID eventId, Instant scheduledAt, Collection<UUID> recipients) {
        if (!enabled || recipients.isEmpty()) return;
        var notification = new DrawScheduledNotification(drawId, eventId, scheduledAt,
                recipients.stream().distinct().toList());
        try {
            var properties = new MessageProperties();
            properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            rabbit.send(EXCHANGE, SCHEDULED_ROUTING_KEY,
                    MessageBuilder.withBody(json.writeValueAsBytes(notification)).andProperties(properties).build());
        } catch (RuntimeException exception) {
            log.warn("Could not publish draw-scheduled notification for draw {}", drawId, exception);
        }
    }
}
