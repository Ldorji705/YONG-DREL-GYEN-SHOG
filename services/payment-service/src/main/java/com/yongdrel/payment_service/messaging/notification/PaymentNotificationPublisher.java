package com.yongdrel.payment_service.messaging.notification;

import com.yongdrel.payment_service.adapter.out.persistence.PaymentEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/**
 * Publishes payment notifications (proof submitted, approved, rejected) for the notification service.
 * Messages are sent only after the decision has committed, and a publishing failure is logged and never
 * fails the payment workflow: email is best effort, the payment state is the source of truth.
 */
@Component
public class PaymentNotificationPublisher {
    public static final String EXCHANGE = "yongdrel.notification.exchange";
    private static final Logger log = LoggerFactory.getLogger(PaymentNotificationPublisher.class);

    public enum Type {
        PROOF_SUBMITTED("payment.proof-submitted"), APPROVED("payment.approved"), REJECTED("payment.rejected");
        final String routingKey;
        Type(String routingKey) { this.routingKey = routingKey; }
    }

    public record PaymentNotification(UUID notificationId, String type, UUID paymentId, UUID orderId,
            UUID lotteryEventId, UUID buyerId, Integer quantity, BigDecimal amount, String currency,
            String reason, Instant occurredAt) {}

    private final RabbitTemplate rabbit;
    private final JsonMapper json = JsonMapper.builder().build();
    private final boolean enabled;

    public PaymentNotificationPublisher(RabbitTemplate rabbit,
            @Value("${app.notifications.publisher.enabled:true}") boolean enabled) {
        this.rabbit = rabbit;
        this.enabled = enabled;
    }

    public void afterCommit(Type type, PaymentEntity payment) {
        if (!enabled || payment == null) return;
        // Deterministic id: a retried decision produces the same notification, which the consumer de-duplicates.
        UUID id = UUID.nameUUIDFromBytes((type.name() + ":" + payment.getId() + ":" + payment.getPaymentProofId())
                .getBytes(StandardCharsets.UTF_8));
        var notification = new PaymentNotification(id, type.name(), payment.getId(), payment.getOrderId(),
                payment.getLotteryEventId(), payment.getUserId(), payment.getQuantity(), payment.getAmount(),
                payment.getCurrency(), type == Type.REJECTED ? payment.getRejectionReason() : null, Instant.now());
        Runnable send = () -> publish(type, notification);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { send.run(); }
            });
        } else {
            send.run();
        }
    }

    private void publish(Type type, PaymentNotification notification) {
        try {
            var properties = new MessageProperties();
            properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            properties.setDeliveryMode(org.springframework.amqp.core.MessageDeliveryMode.PERSISTENT);
            rabbit.send(EXCHANGE, type.routingKey,
                    MessageBuilder.withBody(json.writeValueAsBytes(notification)).andProperties(properties).build());
        } catch (RuntimeException exception) {
            log.warn("Could not publish {} notification for payment {}", type, notification.paymentId(), exception);
        }
    }

    @Configuration
    static class Exchange {
        @Bean
        TopicExchange notificationExchange() {
            return new TopicExchange(EXCHANGE, true, false);
        }
    }
}
