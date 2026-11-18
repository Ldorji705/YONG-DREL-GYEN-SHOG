package com.yongdrel.ticket_issuance_service.integration;

import com.yongdrel.ticket_issuance_service.adapter.out.event.EventServiceAdapter;
import com.yongdrel.ticket_issuance_service.adapter.out.persistence.SpringDataTicketRepository;
import com.yongdrel.ticket_issuance_service.application.service.TicketIssuanceService;
import com.yongdrel.ticket_issuance_service.messaging.PaymentConfirmedListener;
import com.yongdrel.ticket_issuance_service.messaging.event.PaymentConfirmedEvent;
import com.yongdrel.ticket_issuance_service.messaging.outbox.OutboxEventRepository;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.listener.api.ChannelAwareMessageListener;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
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
class PaymentJsonRabbitIntegrationTest {

    @Autowired AmqpAdmin admin;
    @Autowired RabbitTemplate rabbitTemplate;
    @Autowired ConnectionFactory connectionFactory;
    @Autowired JacksonJsonMessageConverter jsonConverter;
    @Autowired TicketIssuanceService ticketService;
    @Autowired SpringDataTicketRepository ticketRepository;
    @Autowired OutboxEventRepository outboxRepository;

    @MockitoBean EventServiceAdapter eventServiceAdapter;

    @Test
    void shouldDeserializeRabbitJsonAndIssueTickets() throws Exception {
        String suffix = UUID.randomUUID().toString();
        String exchangeName = "test.payment.json.exchange." + suffix;
        String queueName = "test.payment.json.queue." + suffix;
        String routingKey = "payment.confirmed";

        UUID orderId = UUID.randomUUID();
        UUID lotteryEventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(eventServiceAdapter.getEvent(lotteryEventId))
                .thenReturn(new EventServiceAdapter.EventInfo(
                        lotteryEventId,
                        "ACTIVE",
                        LocalDateTime.now(ZoneId.of("Asia/Thimphu"))
                                .plusDays(1)
                ));

        PaymentConfirmedEvent original = new PaymentConfirmedEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                orderId,
                lotteryEventId,
                userId,
                3,
                Instant.now()
        );

        long initialOutboxCount = outboxRepository.count();

        AtomicReference<Throwable> listenerError = new AtomicReference<>();
        SimpleMessageListenerContainer container = null;

        try {
            DirectExchange exchange =
                    new DirectExchange(exchangeName, false, true);
            Queue queue = QueueBuilder.nonDurable(queueName).build();

            admin.declareExchange(exchange);
            admin.declareQueue(queue);
            admin.declareBinding(
                    BindingBuilder.bind(queue).to(exchange).with(routingKey)
            );

            PaymentConfirmedListener listener =
                    new PaymentConfirmedListener(ticketService);

            container = new SimpleMessageListenerContainer(connectionFactory);
            container.setQueueNames(queueName);
            container.setConcurrentConsumers(1);
            container.setDefaultRequeueRejected(false);

            container.setMessageListener(
                    (ChannelAwareMessageListener) (message, channel) -> {
                        try {
                            Object decoded = jsonConverter.fromMessage(message);

                            if (!(decoded instanceof PaymentConfirmedEvent event)) {
                                throw new IllegalStateException(
                                        "Unexpected decoded type: " +
                                        decoded.getClass().getName()
                                );
                            }

                            listener.handlePaymentConfirmed(event);
                        } catch (Throwable error) {
                            listenerError.set(error);
                            throw error;
                        }
                    }
            );

            container.start();

            rabbitTemplate.send(
                    exchangeName,
                    routingKey,
                    jsonConverter.toMessage(
                            original,
                            new MessageProperties()
                    )
            );

            long deadline = System.currentTimeMillis() + 15000;

            while (System.currentTimeMillis() < deadline
                    && ticketRepository.findByOrderId(orderId).size() != 3
                    && listenerError.get() == null) {
                Thread.sleep(200);
            }

            assertNull(listenerError.get(),
                    "JSON deserialization or ticket issuance failed");

            assertEquals(3,
                    ticketRepository.findByOrderId(orderId).size());

            assertEquals(initialOutboxCount + 1,
                    outboxRepository.count());

        } finally {
            if (container != null) {
                container.stop();
            }
            admin.deleteQueue(queueName);
            admin.deleteExchange(exchangeName);
        }
    }
}
