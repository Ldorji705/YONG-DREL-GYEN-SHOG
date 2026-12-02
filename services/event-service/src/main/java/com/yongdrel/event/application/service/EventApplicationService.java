
package com.yongdrel.event.application.service;

import com.yongdrel.event.adapter.in.web.dto.EventRequest;
import com.yongdrel.event.adapter.out.persistence.*;
import com.yongdrel.event.domain.model.EventStatus;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.JacksonException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class EventApplicationService {

    private final EventRepository repository;
    private final EventOutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public EventApplicationService(
            EventRepository repository,
            EventOutboxRepository outboxRepository,
            ObjectMapper objectMapper
    ) {
        this.repository = repository;
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    // =========================
    // CREATE EVENT
    // =========================

    @Transactional
    public EventEntity create(EventRequest request, String userId) {
        return create(request, userId, null);
    }

    @Transactional
    public EventEntity create(
            EventRequest request,
            String userId,
            UUID tenantId
    ) {
        validateDates(request);
        validateCapacity(request);

        if (tenantId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A verified tenant is required to create an event"
            );
        }

        EventEntity event = new EventEntity();

        event.createdBy = userId;
        event.tenantId = tenantId;

        apply(event, request);

        // Save event first to obtain its UUID.
        EventEntity saved = repository.save(event);

        // LinkedHashMap supports nullable values.
        Map<String, Object> payloadData = new LinkedHashMap<>();

        payloadData.put("eventId", saved.id.toString());
        payloadData.put("tenantId", tenantId.toString());
        payloadData.put("capacity", saved.maxTickets);
        payloadData.put("ticketPrice", saved.ticketPrice);
        payloadData.put("currency", saved.currency);

        try {
            String payload = objectMapper.writeValueAsString(payloadData);

            // Saved in the same database transaction.
            outboxRepository.save(
                    new EventOutboxEntity(
                            saved.id,
                            "EVENT_CREATED",
                            payload
                    )
            );

        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Failed to serialize event creation message",
                    exception
            );
        }

        return saved;
    }

    // =========================
    // TENANT OWNERSHIP
    // =========================

    @Transactional(readOnly = true)
    public boolean ownsTenant(UUID id, UUID tenantId) {
        EventEntity event = findById(id);

        return tenantId != null
                && tenantId.equals(event.tenantId);
    }

    // =========================
    // EVENT CAPACITY
    // =========================

    @Transactional(readOnly = true)
    public EventEntity capacity(UUID id) {
        return findById(id);
    }

    // =========================
    // EVENTS READY FOR CLOSING
    // =========================

    @Transactional(readOnly = true)
    public List<EventEntity> closing(
            java.time.LocalDateTime before
    ) {
        return repository
                .findTop100ByStatusInAndEndDateBeforeOrderByEndDateAsc(
                        List.of(
                                EventStatus.ACTIVE,
                                EventStatus.SCHEDULED
                        ),
                        before
                );
    }

    // =========================
    // CLOSE EVENT
    // =========================

    @Transactional
    public void close(UUID id) {

        EventEntity event = repository
                .findByIdForUpdate(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Event not found"
                        )
                );

        if (event.endDate.isAfter(
                java.time.LocalDateTime.now(
                        java.time.Clock.systemUTC()
                )
        )) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Event is not closed"
            );
        }

        if (event.status == EventStatus.ACTIVE
                || event.status == EventStatus.SCHEDULED) {

            event.status = EventStatus.COMPLETED;
        }
    }

    // =========================
    // GET ALL EVENTS
    // =========================

    @Transactional(readOnly = true)
    public List<EventEntity> findAll() {
        return repository.findAll();
    }

    // =========================
    // GET EVENT BY ID
    // =========================

    @Transactional(readOnly = true)
    public EventEntity findById(UUID id) {

        return repository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Event not found"
                        )
                );
    }

    // =========================
    // UPDATE EVENT
    // =========================

    @Transactional
    public EventEntity update(
            UUID id,
            EventRequest request,
            String userId
    ) {
        validateDates(request);
        validateCapacity(request);

        EventEntity event = repository
                .findByIdForUpdate(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Event not found"
                        )
                );

        requireOwner(event, userId);

        if (event.status == EventStatus.COMPLETED
                || event.status == EventStatus.CANCELLED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Completed or cancelled events cannot be edited"
            );
        }

        if (request.status() == EventStatus.COMPLETED) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Use the complete action to complete an event"
            );
        }

        if (request.status() == EventStatus.DRAFT
                && event.status != EventStatus.DRAFT
                && event.reservedTickets > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "An event with reserved tickets cannot return to draft"
            );
        }

        if (request.maxTickets() < event.reservedTickets) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Capacity cannot be lower than reserved tickets"
            );
        }

        apply(event, request);

        return repository.save(event);
    }

    // =========================
    // COMPLETE EVENT (events are never deleted)
    // =========================

    @Transactional
    public EventEntity complete(UUID id, String userId) {

        EventEntity event = repository
                .findByIdForUpdate(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Event not found"
                        )
                );

        requireOwner(event, userId);

        if (event.status != EventStatus.ACTIVE
                && event.status != EventStatus.SCHEDULED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only scheduled or active events can be completed"
            );
        }

        java.time.LocalDateTime now = java.time.LocalDateTime.now(
                java.time.Clock.systemUTC()
        );

        if (event.startDate.isAfter(now)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ticket sales have not started yet"
            );
        }

        // Completing closes ticket sales now, so the draw can run on a fixed ticket set.
        if (event.endDate.isAfter(now)) {
            event.endDate = now;
        }

        event.status = EventStatus.COMPLETED;

        return repository.save(event);
    }

    // =========================
    // RESERVE EVENT CAPACITY
    // =========================

    @Transactional
    public void reserveCapacity(
            UUID eventId,
            int quantity
    ) {
        if (quantity < 1 || quantity > 100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Quantity must be between 1 and 100"
            );
        }

        int updated = repository.reserveCapacity(
                eventId,
                quantity
        );

        if (updated == 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Event is inactive or has insufficient capacity"
            );
        }
    }

    // =========================
    // VERIFY EVENT OWNER
    // =========================

    private void requireOwner(
            EventEntity event,
            String userId
    ) {
        if (!event.createdBy.equals(userId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Not event owner"
            );
        }
    }

    // =========================
    // VALIDATE EVENT DATES
    // =========================

    private void validateDates(EventRequest request) {

        if (request.startDate() != null
                && request.endDate() != null
                && !request.endDate().isAfter(
                        request.startDate()
                )) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "End date must be after start date"
            );
        }
    }

    // =========================
    // VALIDATE EVENT CAPACITY
    // =========================

    private void validateCapacity(EventRequest request) {

        if (request.maxTickets() == null
                || request.maxTickets() < 1) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Maximum ticket capacity must be at least 1"
            );
        }
    }

    // =========================
    // APPLY EVENT REQUEST
    // =========================

    private void apply(
            EventEntity event,
            EventRequest request
    ) {
        event.title = request.title().trim();
        event.description = request.description();
        event.status = request.status();

        event.startDate = request.startDate();
        event.endDate = request.endDate();

        event.maxTickets = request.maxTickets();

        event.ticketPrice = request.ticketPrice();
        event.currency = request.currency();
    }
}
