package com.yongdrel.ticket_issuance_service.application.service;

import com.yongdrel.ticket_issuance_service.adapter.out.event.EventServiceAdapter;
import com.yongdrel.ticket_issuance_service.adapter.out.persistence.SpringDataTicketRepository;
import com.yongdrel.ticket_issuance_service.adapter.out.persistence.TicketSequenceEntity;
import com.yongdrel.ticket_issuance_service.adapter.out.persistence.TicketSequenceRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TicketNumberAllocatorTest {
    private final UUID event = UUID.randomUUID();
    private final TicketSequenceRepository sequences = mock(TicketSequenceRepository.class);
    private final SpringDataTicketRepository tickets = mock(SpringDataTicketRepository.class);
    private final EventServiceAdapter events = mock(EventServiceAdapter.class);
    private final TicketNumberAllocator allocator = new TicketNumberAllocator(sequences, tickets, events);

    @Test
    void padsToTheDigitsOfTheEventCapacity() {
        assertEquals("YG-0001", TicketNumberAllocator.format(1, 1000));
        assertEquals("YG-1000", TicketNumberAllocator.format(1000, 1000));
        assertEquals("YG-001", TicketNumberAllocator.format(1, 100));
        assertEquals("YG-042", TicketNumberAllocator.format(42, 500));
        assertEquals("YG-01", TicketNumberAllocator.format(1, 50));
        assertEquals("YG-5", TicketNumberAllocator.format(5, 5));
    }

    @Test
    void firstOrderOfAnEventStartsAtOne() {
        when(events.getCapacity(event)).thenReturn(100);
        when(sequences.findForUpdate(event)).thenReturn(Optional.empty());
        when(tickets.countByEventId(event)).thenReturn(0L);
        when(sequences.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        assertEquals(List.of("YG-001", "YG-002", "YG-003"), allocator.allocate(event, 3));
    }

    @Test
    void laterOrdersContinueTheSequence() {
        when(events.getCapacity(event)).thenReturn(1000);
        TicketSequenceEntity sequence = new TicketSequenceEntity(event, 7);
        when(sequences.findForUpdate(event)).thenReturn(Optional.of(sequence));

        assertEquals(List.of("YG-0008", "YG-0009"), allocator.allocate(event, 2));
        assertEquals(9, sequence.getLastNumber());
        verify(sequences).save(sequence);
    }

    @Test
    void eventsWithOlderTicketsContinueAfterThem() {
        when(events.getCapacity(event)).thenReturn(5);
        when(sequences.findForUpdate(event)).thenReturn(Optional.empty());
        when(tickets.countByEventId(event)).thenReturn(5L);
        when(sequences.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        assertEquals(List.of("YG-6"), allocator.allocate(event, 1));
    }
}
