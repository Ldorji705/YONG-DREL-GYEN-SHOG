package com.yongdrel.event.application.service;

import com.yongdrel.event.adapter.in.web.EventController;
import com.yongdrel.event.adapter.in.web.dto.EventRequest;
import com.yongdrel.event.adapter.out.persistence.EventEntity;
import com.yongdrel.event.adapter.out.persistence.EventOutboxRepository;
import com.yongdrel.event.adapter.out.persistence.EventRepository;
import com.yongdrel.event.domain.model.EventStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EventLifecycleTest {
    private static final String OWNER = UUID.randomUUID().toString();

    private EventRepository repository;
    private EventApplicationService service;
    private EventEntity event;

    @BeforeEach
    void setUp() {
        repository = mock(EventRepository.class);
        service = new EventApplicationService(repository, mock(EventOutboxRepository.class), mock(ObjectMapper.class));
        LocalDateTime now = LocalDateTime.now(Clock.systemUTC());
        event = new EventEntity();
        event.id = UUID.randomUUID();
        event.tenantId = UUID.randomUUID();
        event.createdBy = OWNER;
        event.title = "Raffle";
        event.status = EventStatus.ACTIVE;
        event.startDate = now.minusDays(1);
        event.endDate = now.plusDays(1);
        event.maxTickets = 100;
        when(repository.findByIdForUpdate(event.id)).thenReturn(Optional.of(event));
        when(repository.save(any(EventEntity.class))).thenAnswer(call -> call.getArgument(0));
    }

    private EventRequest request(EventStatus status) {
        return new EventRequest(event.tenantId, "Raffle", null, status, event.startDate, event.endDate,
                100, new BigDecimal("50.00"), "BTN");
    }

    private HttpStatus statusOf(Runnable action) {
        return HttpStatus.valueOf(assertThrows(ResponseStatusException.class, action::run).getStatusCode().value());
    }

    @Test
    void completingAnActiveEventClosesSalesNow() {
        EventEntity completed = service.complete(event.id, OWNER);

        assertEquals(EventStatus.COMPLETED, completed.status);
        assertFalse(completed.endDate.isAfter(LocalDateTime.now(Clock.systemUTC())));
    }

    @Test
    void onlyTheOwnerCanComplete() {
        assertEquals(HttpStatus.FORBIDDEN, statusOf(() -> service.complete(event.id, UUID.randomUUID().toString())));
        assertEquals(EventStatus.ACTIVE, event.status);
    }

    @Test
    void eventsBeforeSalesStartOrAlreadyFinishedCannotBeCompleted() {
        event.status = EventStatus.SCHEDULED;
        event.startDate = LocalDateTime.now(Clock.systemUTC()).plusHours(1);
        assertEquals(HttpStatus.CONFLICT, statusOf(() -> service.complete(event.id, OWNER)));

        event.status = EventStatus.DRAFT;
        assertEquals(HttpStatus.CONFLICT, statusOf(() -> service.complete(event.id, OWNER)));
    }

    @Test
    void completedEventsAreLocked() {
        event.status = EventStatus.COMPLETED;
        assertEquals(HttpStatus.CONFLICT, statusOf(() -> service.update(event.id, request(EventStatus.ACTIVE), OWNER)));
    }

    @Test
    void updateCannotCompleteOrUnpublishSoldEvents() {
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(() -> service.update(event.id, request(EventStatus.COMPLETED), OWNER)));
        event.reservedTickets = 3;
        assertEquals(HttpStatus.CONFLICT, statusOf(() -> service.update(event.id, request(EventStatus.DRAFT), OWNER)));
    }

    @Test
    void activeEventsCanStillBeEdited() {
        EventEntity updated = service.update(event.id, request(EventStatus.ACTIVE), OWNER);
        assertEquals(EventStatus.ACTIVE, updated.status);
    }

    @Test
    void eventsCanNeverBeDeleted() {
        var controller = new EventController(mock(EventApplicationService.class), repository, mock(TenantOwnershipClient.class));
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> controller.delete(event.id));
        assertEquals(HttpStatus.METHOD_NOT_ALLOWED.value(), error.getStatusCode().value());
        verify(repository, never()).delete(any());
    }
}
