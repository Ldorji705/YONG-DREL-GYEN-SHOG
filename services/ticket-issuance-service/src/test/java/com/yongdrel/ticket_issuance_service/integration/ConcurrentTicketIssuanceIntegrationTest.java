package com.yongdrel.ticket_issuance_service.integration;

import com.yongdrel.ticket_issuance_service.adapter.out.event.EventServiceAdapter;
import com.yongdrel.ticket_issuance_service.adapter.out.persistence.SpringDataTicketRepository;
import com.yongdrel.ticket_issuance_service.application.service.TicketIssuanceService;
import com.yongdrel.ticket_issuance_service.dto.IssueTicketRequest;
import com.yongdrel.ticket_issuance_service.messaging.outbox.OutboxEventRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {
        "app.payment.listener.enabled=false",
        "app.outbox.dispatcher.enabled=false"
})
class ConcurrentTicketIssuanceIntegrationTest {

    @Autowired
    private TicketIssuanceService service;

    @Autowired
    private SpringDataTicketRepository ticketRepository;

    @Autowired
    private OutboxEventRepository outboxRepository;

    @MockitoBean
    private EventServiceAdapter eventServiceAdapter;

    @Test
    void concurrentRequestsMustNotCreateDuplicateTickets()
            throws Exception {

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

        IssueTicketRequest request =
                new IssueTicketRequest(
                        orderId, eventId, userId, 3
                );

        long initialOutboxCount = outboxRepository.count();

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            Callable<Boolean> task = () -> {
                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "Timed out waiting to start"
                    );
                }

                try {
                    service.issueTickets(request);
                    return true;
                } catch (RuntimeException exception) {
                    // A competing insert may be rejected by
                    // the database's unique constraint.
                    return false;
                }
            };

            Future<Boolean> first = executor.submit(task);
            Future<Boolean> second = executor.submit(task);

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS),
                    "Both workers must be ready"
            );

            start.countDown();

            boolean firstSucceeded =
                    first.get(20, TimeUnit.SECONDS);

            boolean secondSucceeded =
                    second.get(20, TimeUnit.SECONDS);

            assertTrue(
                    firstSucceeded || secondSucceeded,
                    "At least one issuance must succeed"
            );

            assertEquals(
                    3,
                    ticketRepository.findByOrderId(orderId).size(),
                    "Exactly three tickets must exist"
            );

            assertEquals(
                    initialOutboxCount + 1,
                    outboxRepository.count(),
                    "Exactly one ticket-issued outbox event must be created"
            );

            // A later duplicate request must return
            // the existing tickets without creating more.
            assertEquals(
                    3,
                    service.issueTickets(request).size()
            );

            assertEquals(
                    initialOutboxCount + 1,
                    outboxRepository.count()
            );

        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }
}
