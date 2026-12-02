package com.yongdrel.ticket_issuance_service.application.service;

import com.yongdrel.ticket_issuance_service.adapter.out.event.EventServiceAdapter;
import com.yongdrel.ticket_issuance_service.adapter.out.persistence.*;
import com.yongdrel.ticket_issuance_service.domain.model.TicketStatus;
import com.yongdrel.ticket_issuance_service.dto.*;
import com.yongdrel.ticket_issuance_service.messaging.event.TicketIssuedEvent;
import com.yongdrel.ticket_issuance_service.messaging.outbox.OutboxEventEntity;
import com.yongdrel.ticket_issuance_service.messaging.outbox.OutboxEventRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.*;

@Service
public class TicketIssuanceService {

    private final SpringDataTicketRepository repository;
    private final EventDrawMetadataRepository drawMetadataRepository;
    private final OutboxEventRepository outboxRepository;
    private final JsonMapper jsonMapper;
    private final EventServiceAdapter eventServiceAdapter;
    private final TicketNumberAllocator ticketNumbers;

    public TicketIssuanceService(
            SpringDataTicketRepository repository,
            EventDrawMetadataRepository drawMetadataRepository,
            OutboxEventRepository outboxRepository,
            JsonMapper jsonMapper,
            EventServiceAdapter eventServiceAdapter,
            TicketNumberAllocator ticketNumbers) {

        this.repository = repository;
        this.drawMetadataRepository = drawMetadataRepository;
        this.outboxRepository = outboxRepository;
        this.jsonMapper = jsonMapper;
        this.eventServiceAdapter = eventServiceAdapter;
        this.ticketNumbers = ticketNumbers;
    }

    @Transactional
    public List<TicketResponse> issueTickets(IssueTicketRequest request) {

        // Step 1: Prevent duplicate ticket issuance
        List<TicketEntity> existing =
                repository.findByOrderId(request.orderId());

        if (!existing.isEmpty()) {
            if (existing.size() != request.quantity()
                    || existing.stream().anyMatch(ticket ->
                            !ticket.getEventId().equals(request.eventId())
                            || !ticket.getUserId().equals(request.userId()))) {

                throw new IllegalStateException(
                        "Order already has tickets with different details"
                );
            }

            return existing.stream()
                    .map(TicketResponse::from)
                    .toList();
        }

        // Step 2: Validate the lottery event
        EventServiceAdapter.EventInfo event =
                eventServiceAdapter.getEvent(request.eventId());

        // A payment only exists for an order reserved inside the sales window (the inventory checks that),
        // so tickets are still issued after sales close or the event is completed. They must never be
        // issued once the draw has run, otherwise a ticket could appear that was not in the draw.
        if (!"ACTIVE".equals(event.status()) && !"COMPLETED".equals(event.status())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Tickets can only be issued for active or completed events"
            );
        }

        if (drawMetadataRepository.findById(request.eventId())
                .filter(metadata -> "COMPLETED".equals(metadata.getDrawStatus()))
                .isPresent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The draw for this event has already run"
            );
        }

        // Step 3: Generate tickets
        List<TicketEntity> tickets = new ArrayList<>();
        Instant issuedAt = Instant.now();
        EventDrawMetadataEntity drawMetadata = drawMetadataRepository.findById(request.eventId()).orElse(null);
        List<String> numbers = ticketNumbers.allocate(request.eventId(), request.quantity());

        for (int i = 1; i <= request.quantity(); i++) {
            TicketEntity ticket = new TicketEntity();

            ticket.setId(UUID.randomUUID());
            ticket.setTicketNumber(numbers.get(i - 1));
            ticket.setOrderId(request.orderId());
            ticket.setEventId(request.eventId());
            ticket.setUserId(request.userId());
            ticket.setTicketIndex(i);
            ticket.setStatus(TicketStatus.ISSUED);
            ticket.setIssuedAt(issuedAt);
            if (drawMetadata != null) {
                ticket.setDrawId(drawMetadata.getDrawId());
                ticket.setDrawDate(drawMetadata.getDrawDate());
                ticket.setDrawStatus(drawMetadata.getDrawStatus());
            }

            tickets.add(ticket);
        }

        // Step 4: Save tickets
        List<TicketEntity> savedTickets =
                repository.saveAllAndFlush(tickets);

        // Step 5: Create ticket-issued event
        TicketIssuedEvent eventMessage = new TicketIssuedEvent(
                UUID.randomUUID(),
                request.orderId(),
                request.userId(),
                request.eventId(),
                savedTickets.stream()
                        .map(TicketEntity::getId)
                        .toList(),
                issuedAt
        );

        String payload =
                jsonMapper.writeValueAsString(eventMessage);

        // Step 6: Save event to outbox
        OutboxEventEntity outboxEvent =
                new OutboxEventEntity(
                        "TICKET_ISSUED",
                        payload
                );

        outboxRepository.save(outboxEvent);

        // Step 7: Return issued tickets
        return savedTickets.stream()
                .map(TicketResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UUID> getEligibleTicketIds(UUID eventId) {

        Objects.requireNonNull(
                eventId,
                "Event ID is required"
        );

        return repository.findByEventIdAndStatus(
                eventId,
                TicketStatus.ISSUED
        ).stream()
                .map(TicketEntity::getId)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DrawCandidate> getDrawCandidates(UUID eventId) {
        return repository.findByEventIdAndStatus(eventId, TicketStatus.ISSUED).stream()
                .map(ticket -> new DrawCandidate(ticket.getId(), ticket.getOrderId(), ticket.getEventId(),
                        ticket.getUserId(), ticket.getTicketIndex()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UUID> getUserEventIds(UUID userId) {
        return repository.findByUserId(userId).stream()
                .map(TicketEntity::getEventId).distinct().toList();
    }

    @Transactional
    public void updateDrawMetadata(UUID eventId, UUID drawId, Instant drawDate, String drawStatus) {
        if (eventId == null || drawId == null || drawDate == null
                || !List.of("SCHEDULED", "COMPLETED").contains(drawStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid draw metadata");
        }
        EventDrawMetadataEntity current = drawMetadataRepository.findById(eventId).orElse(null);
        if (current != null && !current.getDrawId().equals(drawId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Event is linked to another draw");
        }
        if (current != null && "COMPLETED".equals(current.getDrawStatus()) && "SCHEDULED".equals(drawStatus)) {
            drawDate = current.getDrawDate();
            drawStatus = current.getDrawStatus();
        }
        if (current == null) {
            drawMetadataRepository.save(new EventDrawMetadataEntity(eventId, drawId, drawDate, drawStatus));
        } else if (!drawDate.equals(current.getDrawDate()) || !drawStatus.equals(current.getDrawStatus())) {
            current.update(drawId, drawDate, drawStatus);
            drawMetadataRepository.save(current);
        }

        List<TicketEntity> tickets = repository.findByEventId(eventId);
        for (TicketEntity ticket : tickets) {
            if (ticket.getDrawId() != null && !ticket.getDrawId().equals(drawId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket is linked to another draw");
            }
        }
        boolean changed = false;
        for (TicketEntity ticket : tickets) {
            if ("COMPLETED".equals(ticket.getDrawStatus()) && "SCHEDULED".equals(drawStatus)) continue;
            if (!drawId.equals(ticket.getDrawId()) || !drawDate.equals(ticket.getDrawDate())
                    || !drawStatus.equals(ticket.getDrawStatus())) {
                ticket.setDrawId(drawId);
                ticket.setDrawDate(drawDate);
                ticket.setDrawStatus(drawStatus);
                changed = true;
            }
        }
        if (changed) repository.saveAll(tickets);
    }

    /** Printed ticket numbers (e.g. YG-01) for the given ticket IDs; unknown IDs are omitted. */
    @Transactional(readOnly = true)
    public List<TicketNumber> getTicketNumbers(List<UUID> ticketIds) {
        return repository.findAllById(ticketIds).stream()
                .map(ticket -> new TicketNumber(ticket.getId(), ticket.getTicketNumber()))
                .toList();
    }

    public record TicketNumber(UUID ticketId, String ticketNumber) {}

    public record DrawCandidate(UUID ticketId, UUID orderId, UUID eventId, UUID userId, int ticketIndex) {}

    @Transactional(readOnly = true)
    public List<TicketResponse> getUserTickets(UUID userId) {

        return repository.findByUserId(userId)
                .stream()
                .map(TicketResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<TicketResponse> getTicket(UUID ticketId) {

        return repository.findById(ticketId)
                .map(TicketResponse::from);
    }
}
