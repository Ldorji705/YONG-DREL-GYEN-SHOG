package com.yongdrel.ticket_issuance_service.integration;

import com.yongdrel.ticket_issuance_service.TicketIssuanceServiceApplication;
import com.yongdrel.ticket_issuance_service.adapter.out.event.EventServiceAdapter;
import com.yongdrel.ticket_issuance_service.adapter.out.persistence.SpringDataTicketRepository;
import com.yongdrel.ticket_issuance_service.messaging.RabbitMQConfig;
import com.yongdrel.ticket_issuance_service.messaging.event.PaymentConfirmedEvent;
import com.yongdrel.ticket_issuance_service.messaging.outbox.OutboxEventRepository;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ActiveProfiles("int07")
@SpringBootTest(
    classes = TicketIssuanceServiceApplication.class,
    properties = {
        "app.payment.listener.enabled=true",
        "app.outbox.dispatcher.enabled=false",
        "spring.rabbitmq.virtual-host=yongdrel_int07_test",
        "spring.datasource.url=jdbc:mysql://localhost:3307/yongdrel_tickets_test"
    }
)
class Int07RabbitListenerIntegrationTest {

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private SpringDataTicketRepository ticketRepository;

    @Autowired
    private OutboxEventRepository outboxRepository;

    @MockitoBean
    private EventServiceAdapter eventServiceAdapter;

    private final JsonMapper mapper =
            JsonMapper.builder().findAndAddModules().build();

    @Test
    void paymentConfirmationShouldIssueTicketsExactlyOnce() throws Exception {

        UUID eventId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID lotteryEventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(eventServiceAdapter.getEvent(lotteryEventId))
                .thenReturn(new EventServiceAdapter.EventInfo(
                        lotteryEventId,
                        "ACTIVE",
                        LocalDateTime.now().plusDays(7)
                ));

        PaymentConfirmedEvent event = new PaymentConfirmedEvent(
                eventId,
                paymentId,
                orderId,
                lotteryEventId,
                userId,
                3,
                Instant.now()
        );

        long initialOutboxCount = outboxRepository.count();

        byte[] json = mapper.writeValueAsString(event)
                .getBytes(StandardCharsets.UTF_8);

        Message message = MessageBuilder.withBody(json)
                .setContentType("application/json")
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();

        rabbitTemplate.send(
                RabbitMQConfig.PAYMENT_EXCHANGE,
                "payment.confirmed",
                message
        );

        assertTrue(
                waitForTicketCount(orderId, 3, 20),
                "Expected three tickets after payment confirmation"
        );

        assertEquals(
                initialOutboxCount + 1,
                outboxRepository.count(),
                "Expected one ticket-issued outbox event"
        );

        // Publish the same confirmation again.
        rabbitTemplate.send(
                RabbitMQConfig.PAYMENT_EXCHANGE,
                "payment.confirmed",
                message
        );

        // Allow the asynchronous listener to process the duplicate.
        TimeUnit.SECONDS.sleep(3);

        assertEquals(
                3,
                ticketRepository.findByOrderId(orderId).size(),
                "Duplicate payment must not create additional tickets"
        );

        assertEquals(
                initialOutboxCount + 1,
                outboxRepository.count(),
                "Duplicate payment must not create another outbox event"
        );
    }

    private boolean waitForTicketCount(
            UUID orderId,
            int expected,
            int timeoutSeconds
    ) throws InterruptedException {

        long deadline = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(timeoutSeconds);

        while (System.nanoTime() < deadline) {
            if (ticketRepository.findByOrderId(orderId).size() == expected) {
                return true;
            }

            TimeUnit.MILLISECONDS.sleep(250);
        }

        return false;
    }
}
