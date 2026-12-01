
package com.yongdrel.ticket_inventory_service.adapter.in.messaging;

import com.yongdrel.ticket_inventory_service.application.service.EventInventoryInitializer;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@Component
public class EventCreatedListener {

    private final EventInventoryInitializer initializer;
    private final ObjectMapper objectMapper;

    public EventCreatedListener(
            EventInventoryInitializer initializer,
            ObjectMapper objectMapper
    ) {
        this.initializer = initializer;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = EventRabbitConfig.QUEUE)
    public void handle(String payload) {

        JsonNode event = objectMapper.readTree(payload);

        if (event == null
                || !event.hasNonNull("eventId")
                || !event.hasNonNull("tenantId")
                || !event.hasNonNull("capacity")) {

            throw new IllegalArgumentException(
                    "Invalid EVENT_CREATED message: missing required fields"
            );
        }

        UUID eventId = UUID.fromString(
                event.get("eventId").asText()
        );

        UUID tenantId = UUID.fromString(
                event.get("tenantId").asText()
        );

        int capacity = event.get("capacity").asInt();

        initializer.initialize(
                eventId,
                tenantId,
                capacity
        );
    }
}
