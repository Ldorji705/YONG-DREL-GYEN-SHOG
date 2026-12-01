package com.yongdrel.event.adapter.out.messaging;

import com.yongdrel.event.adapter.out.persistence.EventOutboxEntity;
import com.yongdrel.event.adapter.out.persistence.EventOutboxRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(
        name = "app.outbox.dispatcher.enabled",
        havingValue = "true"
)
public class EventOutboxDispatcher {

    private static final Logger log =
            LoggerFactory.getLogger(EventOutboxDispatcher.class);

    private final EventOutboxRepository repository;
    private final RabbitTemplate rabbitTemplate;

    @Value("${app.rabbitmq.event.exchange:yongdrel.events}")
    private String exchange;

    @Value("${app.rabbitmq.event.created-routing-key:event.created}")
    private String routingKey;

    public EventOutboxDispatcher(
            EventOutboxRepository repository,
            RabbitTemplate rabbitTemplate
    ) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
    }

    @Scheduled(
            fixedDelayString =
                    "${app.outbox.dispatcher.fixed-delay-ms:5000}"
    )
    public void dispatch() {

        for (EventOutboxEntity event :
                repository.findTop20ByPublishedFalseOrderByCreatedAtAsc()) {

            try {
                Message message = MessageBuilder
                        .withBody(
                                event.getPayload().getBytes(
                                        StandardCharsets.UTF_8
                                )
                        )
                        .setContentType("application/json")
                        .setDeliveryMode(
                                MessageDeliveryMode.PERSISTENT
                        )
                        .setMessageId(event.getId().toString())
                        .setHeader(
                                "eventType",
                                event.getEventType()
                        )
                        .build();

                CorrelationData correlationData =
                        new CorrelationData(
                                event.getId().toString()
                        );

                rabbitTemplate.send(
                        exchange,
                        routingKey,
                        message,
                        correlationData
                );

                CorrelationData.Confirm confirm =
                        correlationData.getFuture()
                                .get(10, TimeUnit.SECONDS);

                if (!confirm.isAck()) {
                    log.warn(
                            "RabbitMQ rejected outbox message {}: {}",
                            event.getId(),
                            confirm.getReason()
                    );
                    continue;
                }

                if (correlationData.getReturned() != null) {
                    log.warn(
                            "Outbox message {} was unroutable",
                            event.getId()
                    );
                    continue;
                }

                event.markPublished();
                repository.save(event);

                log.info(
                        "Published EVENT_CREATED for event {}",
                        event.getEventId()
                );

            } catch (Exception exception) {
                log.error(
                        "Failed to dispatch outbox message {}",
                        event.getId(),
                        exception
                );
            }
        }
    }
}
