package com.yongdrel.ticket_issuance_service.application.service;

import com.yongdrel.ticket_issuance_service.adapter.out.event.EventServiceAdapter;
import com.yongdrel.ticket_issuance_service.adapter.out.persistence.SpringDataTicketRepository;
import com.yongdrel.ticket_issuance_service.adapter.out.persistence.TicketSequenceEntity;
import com.yongdrel.ticket_issuance_service.adapter.out.persistence.TicketSequenceRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Hands out readable, sequential ticket numbers per event: YG-0001, YG-0002 ... padded to the number of
 * digits in the event's ticket capacity (capacity 1000 -> 4 digits, 100 -> 3 digits).
 * The event's counter row is locked for the rest of the issuing transaction, so concurrent orders never share a number.
 */
@Component
public class TicketNumberAllocator {
    private final TicketSequenceRepository sequences;
    private final SpringDataTicketRepository tickets;
    private final EventServiceAdapter events;

    public TicketNumberAllocator(TicketSequenceRepository sequences, SpringDataTicketRepository tickets,
            EventServiceAdapter events) {
        this.sequences = sequences;
        this.tickets = tickets;
        this.events = events;
    }

    @Transactional
    public List<String> allocate(UUID eventId, int quantity) {
        if (quantity < 1) throw new IllegalArgumentException("Quantity must be positive");
        int capacity = events.getCapacity(eventId);
        // First ticket of an event: continue after any tickets it already has (issued before sequential numbering).
        TicketSequenceEntity sequence = sequences.findForUpdate(eventId).orElseGet(() ->
                sequences.saveAndFlush(new TicketSequenceEntity(eventId, tickets.countByEventId(eventId))));
        long first = sequence.getLastNumber() + 1;
        sequence.setLastNumber(sequence.getLastNumber() + quantity);
        sequences.save(sequence);
        List<String> numbers = new ArrayList<>(quantity);
        for (int i = 0; i < quantity; i++) numbers.add(format(first + i, capacity));
        return numbers;
    }

    static String format(long number, int capacity) {
        int width = String.valueOf(Math.max(capacity, 1)).length();
        return "YG-" + String.format("%0" + width + "d", number);
    }
}
