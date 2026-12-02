package com.yongdrel.lotterydraw.application.service;

import com.yongdrel.lotterydraw.adapter.out.persistence.DrawEntity;
import com.yongdrel.lotterydraw.adapter.out.persistence.DrawRepository;
import com.yongdrel.lotterydraw.adapter.out.winner.DrawWinnerClient;
import com.yongdrel.lotterydraw.application.port.EligibleTicketPort;
import com.yongdrel.lotterydraw.application.port.EventEligibilityPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class ScheduledDrawUseCaseTest {
    @Mock DrawRepository draws;
    @Mock EventEligibilityPort events;
    @Mock EligibleTicketPort tickets;
    @Mock DrawWinnerClient winners;
    @Mock PlatformTransactionManager transactions;
    @Mock com.yongdrel.lotterydraw.adapter.out.notification.DrawNotificationPublisher notifications;

    LotteryDrawApplicationService service;
    final UUID eventId = UUID.randomUUID();
    final UUID organizer = UUID.randomUUID();
    final String token = "organizer-jwt";

    @BeforeEach
    void setUp() {
        lenient().when(transactions.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());
        service = new LotteryDrawApplicationService(draws, events, tickets, winners, transactions, notifications);
    }

    @Test
    void createsDedicatedScheduledDrawAndReusesItsIdWhenExecuted() throws Exception {
        Instant scheduledAt = Instant.now().plusSeconds(60);
        UUID ticketId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID prizeId = UUID.randomUUID();
        AtomicReference<DrawEntity> persisted = new AtomicReference<>();
        when(draws.findByEventId(eventId)).thenAnswer(invocation -> Optional.ofNullable(persisted.get()));
        when(draws.findById(any())).thenAnswer(invocation -> Optional.ofNullable(persisted.get()));
        when(draws.saveAndFlush(any(DrawEntity.class))).thenAnswer(invocation -> {
            DrawEntity draw = invocation.getArgument(0);
            persisted.set(draw);
            return draw;
        });
        when(tickets.getEligibleTickets(eventId))
                .thenReturn(List.of(new EligibleTicketPort.EligibleTicket(ticketId, buyerId)));

        DrawEntity created = service.scheduleDraw(eventId, scheduledAt, organizer.toString(), token);
        assertEquals("SCHEDULED", created.getStatus());
        Field scheduledAtField = DrawEntity.class.getDeclaredField("scheduledAt");
        scheduledAtField.setAccessible(true);
        scheduledAtField.set(persisted.get(), Instant.now().minusSeconds(1));
        DrawEntity completed = service.executeDraw(eventId, 1, List.of(prizeId), organizer.toString(), token);

        assertEquals(created.getId(), completed.getId());
        assertEquals("COMPLETED", completed.getStatus());
        assertEquals(ticketId, completed.getWinners().get(0).getTicketId());
        verify(events).verifyEventOwner(eventId, organizer.toString(), token);
        verify(tickets).updateDrawMetadata(argThat(metadata ->
                metadata.drawId().equals(created.getId()) && metadata.status().equals("SCHEDULED")));
        verify(tickets).updateDrawMetadata(argThat(metadata ->
                metadata.drawId().equals(created.getId()) && metadata.status().equals("COMPLETED")));
        verify(notifications, times(1)).drawScheduled(eq(created.getId()), eq(eventId), any(),
                argThat(recipients -> recipients.size() == 1 && recipients.contains(buyerId)));
        assertFalse(completed.isRevealed(Instant.now()), "Results stay hidden during the countdown");
        assertTrue(completed.isRevealed(completed.getExecutedAt().plus(DrawEntity.REVEAL_DELAY)));
    }

    @Test
    void rejectsPastScheduleWithoutCallingOwnershipPort() {
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.scheduleDraw(eventId, Instant.now().minusSeconds(1), organizer.toString(), token));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(events, draws);
    }

    @Test
    void studentDrawsAreLoadedOnlyForEventsInTheirOwnTicketServiceResponse() {
        UUID userId = UUID.randomUUID();
        DrawEntity scheduled = DrawEntity.scheduled(eventId, organizer.toString(), Instant.now().plusSeconds(30));
        when(tickets.getUserEventIds(userId)).thenReturn(List.of(eventId));
        when(draws.findAllByEventIdIn(List.of(eventId))).thenReturn(List.of(scheduled));

        assertEquals(List.of(scheduled), service.getStudentDraws(userId.toString()));

        verify(tickets).getUserEventIds(userId);
        verify(draws).findAllByEventIdIn(List.of(eventId));
        verifyNoInteractions(events, winners);
    }
}
