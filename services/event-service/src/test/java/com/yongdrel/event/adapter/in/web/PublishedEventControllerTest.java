package com.yongdrel.event.adapter.in.web;

import com.yongdrel.event.adapter.out.persistence.EventEntity;
import com.yongdrel.event.adapter.out.persistence.EventRepository;
import com.yongdrel.event.domain.model.EventStatus;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PublishedEventControllerTest {
    private final EventRepository repository = mock(EventRepository.class);
    private final PublishedEventController controller = new PublishedEventController(repository);

    @Test
    void publicListRequestsOnlyPublishedStates() {
        var statuses = List.of(EventStatus.SCHEDULED, EventStatus.ACTIVE, EventStatus.COMPLETED);
        var active = event(EventStatus.ACTIVE);
        when(repository.findTop100ByStatusInOrderByEndDateAscIdAsc(statuses)).thenReturn(List.of(active));
        assertEquals(active.id, controller.list().get(0).id());
        verify(repository).findTop100ByStatusInOrderByEndDateAscIdAsc(statuses);
    }

    @Test
    void draftCancelledAndUnknownDetailsAreNotPublic() {
        for (var state : List.of(EventStatus.DRAFT, EventStatus.CANCELLED)) {
            var hidden = event(state);
            when(repository.findById(hidden.id)).thenReturn(Optional.of(hidden));
            assertEquals(404, assertThrows(ResponseStatusException.class, () -> controller.get(hidden.id))
                    .getStatusCode().value());
        }
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> controller.get(UUID.randomUUID()))
                .getStatusCode().value());
    }

    private static EventEntity event(EventStatus status) {
        var event = new EventEntity();
        event.id = UUID.randomUUID();
        event.status = status;
        return event;
    }
}
