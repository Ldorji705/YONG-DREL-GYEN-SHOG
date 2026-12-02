package com.yongdrel.ticket_issuance_service.application.service;

import com.yongdrel.ticket_issuance_service.adapter.out.event.EventServiceAdapter;
import com.yongdrel.ticket_issuance_service.adapter.out.persistence.*;
import com.yongdrel.ticket_issuance_service.dto.IssueTicketRequest;
import com.yongdrel.ticket_issuance_service.messaging.outbox.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TicketIssuanceRulesTest {
    private final UUID event = UUID.randomUUID();
    private final IssueTicketRequest request = new IssueTicketRequest(UUID.randomUUID(), event, UUID.randomUUID(), 2);
    private SpringDataTicketRepository tickets;
    private EventDrawMetadataRepository draws;
    private EventServiceAdapter events;
    private TicketIssuanceService service;

    @BeforeEach
    void setUp() {
        tickets = mock(SpringDataTicketRepository.class);
        draws = mock(EventDrawMetadataRepository.class);
        events = mock(EventServiceAdapter.class);
        when(tickets.findByOrderId(any())).thenReturn(List.of());
        when(tickets.saveAllAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        service = new TicketIssuanceService(tickets, draws, mock(OutboxEventRepository.class), JsonMapper.builder().build(), events,
                new TicketNumberAllocator(null, null, null) { @Override public java.util.List<String> allocate(java.util.UUID event, int quantity) { return java.util.stream.IntStream.rangeClosed(1, quantity).mapToObj(n -> "YG-" + n).toList(); } });
    }

    private void eventStatus(String status) {
        // Sales already closed: completing an event moves its end date to the completion time.
        when(events.getEvent(event)).thenReturn(new EventServiceAdapter.EventInfo(event, status, LocalDateTime.now().minusMinutes(5)));
    }

    @Test
    void paidOrdersGetTicketsAfterTheEventIsCompleted() {
        eventStatus("COMPLETED");
        when(draws.findById(event)).thenReturn(Optional.empty());

        assertEquals(2, service.issueTickets(request).size());
    }

    @Test
    void noTicketsAreIssuedOnceTheDrawHasRun() {
        eventStatus("COMPLETED");
        when(draws.findById(event)).thenReturn(Optional.of(new EventDrawMetadataEntity(event, UUID.randomUUID(), Instant.now(), "COMPLETED")));

        var error = assertThrows(ResponseStatusException.class, () -> service.issueTickets(request));
        assertEquals(HttpStatus.CONFLICT.value(), error.getStatusCode().value());
        verify(tickets, never()).saveAll(any());
    }

    @Test
    void draftOrCancelledEventsNeverGetTickets() {
        for (String status : List.of("DRAFT", "SCHEDULED", "CANCELLED")) {
            reset(events);
            eventStatus(status);
            assertThrows(ResponseStatusException.class, () -> service.issueTickets(request));
        }
        verify(tickets, never()).saveAll(any());
    }
}
