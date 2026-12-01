package com.yongdrel.ticket_issuance_service.integration;

import com.yongdrel.ticket_issuance_service.TicketIssuanceServiceApplication;
import com.yongdrel.ticket_issuance_service.application.service.TicketIssuanceService;
import com.yongdrel.ticket_issuance_service.messaging.PaymentConfirmedListener;
import com.yongdrel.ticket_issuance_service.adapter.out.event.EventServiceAdapter;
import com.yongdrel.ticket_issuance_service.adapter.out.persistence.SpringDataTicketRepository;
import com.yongdrel.ticket_issuance_service.messaging.RabbitMQConfig;
import com.yongdrel.ticket_issuance_service.messaging.event.PaymentConfirmedEvent;
import com.yongdrel.ticket_issuance_service.messaging.outbox.OutboxEventRepository;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.mysql.MySQLContainer;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@EnabledIfEnvironmentVariable(named = "RUN_TICKET_ISSUANCE_ISOLATED_TESTS", matches = "true")
@SpringBootTest(
    classes = TicketIssuanceServiceApplication.class,
    properties = {
        "app.payment.listener.enabled=true",
        "app.outbox.dispatcher.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create",
        "app.internal.event-api-key=isolated-event",
        "app.internal.api-key=isolated-ticket",
        "app.services.event-url=http://127.0.0.1:1"
    }
)
class Int07RabbitListenerIntegrationTest {

    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
            .withTmpFs(Map.of("/var/lib/mysql", "rw"));
    private static final String BROKER_PASSWORD = UUID.randomUUID().toString();
    private static final GenericContainer<?> RABBIT = new GenericContainer<>("rabbitmq:3.13-management")
            .withEnv("RABBITMQ_DEFAULT_USER", "fixture")
            .withEnv("RABBITMQ_DEFAULT_PASS", BROKER_PASSWORD)
            .withExposedPorts(5672)
            .withEnv("RABBITMQ_SERVER_ADDITIONAL_ERL_ARGS", "+S 2:2 +A 4")
            .withStartupTimeout(java.time.Duration.ofMinutes(2))
            .withTmpFs(Map.of("/var/lib/rabbitmq", "rw"));
    @TempDir static Path temp;

    @DynamicPropertySource
    static void databaseAndBroker(DynamicPropertyRegistry registry) throws Exception {
        Path publicKey = temp.resolve("public.pem");
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String encoded = Base64.getMimeEncoder(64, new byte[]{'\n'})
                .encodeToString(generator.generateKeyPair().getPublic().getEncoded());
        Files.writeString(publicKey, "-----BEGIN PUBLIC KEY-----\n" + encoded + "\n-----END PUBLIC KEY-----\n");
        MYSQL.start();
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("app.payment.listener.enabled", () -> !databaseOnly());
        if (!databaseOnly()) {
            RABBIT.start();
            registry.add("spring.rabbitmq.host", RABBIT::getHost);
            registry.add("spring.rabbitmq.port", () -> RABBIT.getMappedPort(5672));
            registry.add("spring.rabbitmq.username", () -> "fixture");
            registry.add("spring.rabbitmq.password", () -> BROKER_PASSWORD);
        } else {
            registry.add("spring.rabbitmq.host", () -> "127.0.0.1");
            registry.add("spring.rabbitmq.port", () -> 1);
            registry.add("spring.rabbitmq.password", () -> BROKER_PASSWORD);
        }
        registry.add("spring.security.oauth2.resourceserver.jwt.public-key-location", () -> publicKey.toUri().toString());
    }

    @AfterAll
    static void stopContainers() {
        try {
            if (!databaseOnly()) RABBIT.stop();
        } finally {
            MYSQL.stop();
        }
    }

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private SpringDataTicketRepository ticketRepository;

    @Autowired
    private OutboxEventRepository outboxRepository;

    @MockitoBean
    private EventServiceAdapter eventServiceAdapter;

    // The real Rabbit listener declares its queue and exchanges when it connects.
    @MockitoBean(name = "declareTicketExchange")
    private org.springframework.boot.ApplicationRunner exchangeInitializer;

    private final JsonMapper mapper =
            JsonMapper.builder().findAndAddModules().build();

    @Autowired
    private TicketIssuanceService ticketService;

    private static boolean databaseOnly() {
        return "true".equals(System.getenv("RUN_TICKET_DATABASE_ONLY"));
    }

    @Test
    void duplicateConfirmationPersistsOneOwnedTicket() {
        UUID lottery = UUID.randomUUID(), order = UUID.randomUUID(), buyer = UUID.randomUUID();
        when(eventServiceAdapter.getEvent(lottery)).thenReturn(new EventServiceAdapter.EventInfo(
                lottery, "ACTIVE", LocalDateTime.now(ZoneOffset.UTC).plusHours(1)));
        var event = new PaymentConfirmedEvent(UUID.randomUUID(), UUID.randomUUID(), order,
                lottery, buyer, 1, Instant.now());
        var listener = new PaymentConfirmedListener(ticketService);
        listener.handlePaymentConfirmed(event);
        listener.handlePaymentConfirmed(event);
        assertEquals(1, ticketRepository.findByOrderId(order).size());
        var issued = ticketService.getUserTickets(buyer);
        assertEquals(1, issued.size());
        assertEquals(lottery, issued.get(0).eventId());
        assertEquals(order, issued.get(0).orderId());
        assertTrue(ticketService.getUserTickets(UUID.randomUUID()).isEmpty());
    }

    @Test
    @DisabledIfEnvironmentVariable(named = "RUN_TICKET_DATABASE_ONLY", matches = "true")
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
                        LocalDateTime.now(ZoneOffset.UTC).plusHours(1)
                ));

        PaymentConfirmedEvent event = new PaymentConfirmedEvent(
                eventId,
                paymentId,
                orderId,
                lotteryEventId,
                userId,
                1,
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
                waitForTicketCount(orderId, 1, 20),
                "Expected one ticket after payment confirmation"
        );

        var ticket = ticketRepository.findByOrderId(orderId).get(0);
        assertEquals(userId, ticket.getUserId());
        assertEquals(lotteryEventId, ticket.getEventId());
        assertEquals("ISSUED", ticket.getStatus().name());
        assertEquals(initialOutboxCount + 1, outboxRepository.count());

        // Publish the same confirmation again.
        rabbitTemplate.send(
                RabbitMQConfig.PAYMENT_EXCHANGE,
                "payment.confirmed",
                message
        );

        // Allow the asynchronous listener to process the duplicate.
        TimeUnit.SECONDS.sleep(3);

        assertEquals(
                1,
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
