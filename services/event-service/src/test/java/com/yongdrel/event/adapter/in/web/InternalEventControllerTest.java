package com.yongdrel.event.adapter.in.web;

import com.yongdrel.event.adapter.out.persistence.EventEntity;
import com.yongdrel.event.application.service.EventApplicationService;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InternalEventControllerTest {
    @Test
    void internalEventInfoIncludesTitle() {
        var service = mock(EventApplicationService.class);
        var controller = new InternalEventController(service, "isolated-key");
        UUID eventId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        var entity = new EventEntity();
        entity.id = eventId;
        entity.tenantId = tenantId;
        entity.title = "Trusted title";
        when(service.findById(eventId)).thenReturn(entity);

        var info = controller.getEvent(eventId, "isolated-key");

        assertEquals(eventId, info.id());
        assertEquals(tenantId, info.tenantId());
        assertEquals("Trusted title", info.title());
    }
}
