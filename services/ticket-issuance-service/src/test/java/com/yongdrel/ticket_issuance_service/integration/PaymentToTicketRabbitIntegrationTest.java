package com.yongdrel.ticket_issuance_service.integration;

import com.yongdrel.ticket_issuance_service.adapter.out.event.EventServiceAdapter;
import com.yongdrel.ticket_issuance_service.adapter.out.persistence.SpringDataTicketRepository;
import com.yongdrel.ticket_issuance_service.application.service.TicketIssuanceService;
import com.yongdrel.ticket_issuance_service.messaging.PaymentConfirmedListener;
import com.yongdrel.ticket_issuance_service.messaging.event.PaymentConfirmedEvent;
import com.yongdrel.ticket_issuance_service.messaging.outbox.OutboxEventRepository;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.listener.api.ChannelAwareMessageListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {
        "app.payment.listener.enabled=false",
        "app.outbox.dispatcher.enabled=false"
})
class PaymentToTicketRabbitIntegrationTest {

    @Autowired
    private AmqpAdmin admin;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private ConnectionFactory connectionFactory;

    @Autowired
    private TicketIssuanceService ticketService;

    @Autowired
    private SpringDataTicketRepository ticketRepository;

    @Autowired
    private OutboxEventRepository outboxRepository;

    @MockitoBean
    private EventServiceAdapter eventServiceAdapter;

    @Test
    void paymentConfirmationShouldIssueTicketsThroughRabbitMQ()
            throws Exception {

        String suffix = UUID.randomUUID().toString();
        String exchangeName = "test.payment.exchange." + suffix;
        String queueName = "test.payment.queue." + suffix;
        String routingKey = "payment.confirmed";

        UUID orderId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(eventServiceAdapter.getEvent(eventId))
                .thenReturn(new EventServiceAdapter.EventInfo(
                        eventId,
                        "ACTIVE",
                        LocalDateTime.now(
                                ZoneId.of("Asia/Thimphu")
                        ).plusDays(1)
                ));

        PaymentConfirmedEvent event = new PaymentConfirmedEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                orderId,
                eventId,
                userId,
                3,
                Instant.now()
        );

        long initialOutboxCount = outboxRepository.count();

        SimpleMessageListenerContainer container = null;
        AtomicReference<Throwable> listenerError =
                new AtomicReference<>();

        try {
            admin.declareExchange(
                    new DirectExchange(exchangeName, false, true)
            );

            admin.declareQueue(
                    QueueBuilder.nonDurable(queueName).build()
            );

            admin.declareBinding(
                    BindingBuilder.bind(new Queue(queueName, false))
                            .to(new DirectExchange(exchangeName, false, true))
                            .with(routingKey)
            );

            PaymentConfirmedListener listener =
                    new PaymentConfirmedListener(ticketService);

            SimpleRabbitListenerContainerFactory factory =
                    new SimpleRabbitListenerContainerFactory();

            factory.setConnectionFactory(connectionFactory);
            factory.setConcurrentConsumers(1);
            factory.setDefaultRequeueRejected(false);

            container = factory.createListenerContainer();
            container.setQueueNames(queueName);

            container.setMessageListener(
                    (ChannelAwareMessageListener) (message, channel) -> {
                        try {
                            listener.handlePaymentConfirmed(event);
                        } catch (Throwable error) {
                            listenerError.set(error);
                            throw error;
                        }
                    }
            );

            container.start();

            rabbitTemplate.convertAndSend(
                    exchangeName,
                    routingKey,
                    "test-payment-" + suffix
            );

            long deadline = System.currentTimeMillis() + 15000;

            while (System.currentTimeMillis() < deadline
                    && ticketRepository.findByOrderId(orderId).size() != 3
                    && listenerError.get() == null) {
                Thread.sleep(200);
            }

            assertNull(listenerError.get(),
                    "Payment listener must not fail");

            assertEquals(
                    3,
                    ticketRepository.findByOrderId(orderId).size(),
                    "Three tickets should be persisted"
            );

            assertEquals(
                    initialOutboxCount + 1,
                    outboxRepository.count(),
                    "One ticket-issued outbox event should be created"
            );

        } finally {
            if (container != null) {
                container.stop();
            }

            admin.deleteQueue(queueName);
            admin.deleteExchange(exchangeName);
        }
    }
}
