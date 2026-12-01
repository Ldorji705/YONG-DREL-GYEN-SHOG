package com.yongdrel.event.adapter.in.web;

import com.yongdrel.event.adapter.out.persistence.EventEntity;
import com.yongdrel.event.adapter.out.persistence.EventRepository;
import com.yongdrel.event.domain.model.EventStatus;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/events/published")
public class PublishedEventController {
    private static final List<EventStatus> VISIBLE = List.of(
            EventStatus.SCHEDULED, EventStatus.ACTIVE, EventStatus.COMPLETED);
    private final EventRepository repository;

    public PublishedEventController(EventRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<PublishedEvent> list() {
        return repository.findTop100ByStatusInOrderByEndDateAscIdAsc(VISIBLE)
                .stream().map(PublishedEvent::from).toList();
    }

    @GetMapping("/{id}")
    public PublishedEvent get(@PathVariable UUID id) {
        return repository.findById(id)
                .filter(event -> VISIBLE.contains(event.status))
                .map(PublishedEvent::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
    }

    public record PublishedEvent(UUID id, String title, String description, EventStatus status,
                                 LocalDateTime startDate, LocalDateTime endDate,
                                 BigDecimal ticketPrice, String currency) {
        static PublishedEvent from(EventEntity event) {
            return new PublishedEvent(event.id, event.title, event.description, event.status,
                    event.startDate, event.endDate, event.ticketPrice, event.currency);
        }
    }
}
