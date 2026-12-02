package com.yongdrel.ticket_issuance_service.adapter.out.event;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.UUID;

@Component
public class EventServiceAdapter {

    private final RestClient client;

    public EventServiceAdapter(
            @Value("${app.services.event-url}") String url,
            @Value("${app.internal.event-api-key}") String apiKey) {

        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "Event internal API key is required"
            );
        }

        this.client = RestClient.builder()
                .baseUrl(url)
                .defaultHeader("X-Internal-API-Key", apiKey)
                .build();
    }

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    public record EventInfo(
            UUID id,
            String status,
            LocalDateTime endDate
    ) {}

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    public record Capacity(UUID eventId, Integer capacity) {}

    /** The event's maximum number of tickets (used to pad ticket numbers). */
    public int getCapacity(UUID eventId) {
        try {
            Capacity capacity = client.get()
                    .uri("/internal/events/{id}/capacity", eventId)
                    .retrieve()
                    .body(Capacity.class);
            if (capacity == null || !eventId.equals(capacity.eventId())
                    || capacity.capacity() == null || capacity.capacity() < 1) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid Event Service capacity response");
            }
            return capacity.capacity();
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to retrieve event capacity", exception);
        }
    }

    public EventInfo getEvent(UUID eventId) {

        try {
            EventInfo event = client.get()
                    .uri("/internal/events/{id}", eventId)
                    .retrieve()
                    .body(EventInfo.class);

            if (event == null
                    || !eventId.equals(event.id())
                    || event.status() == null
                    || event.endDate() == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        "Invalid Event Service response"
                );
            }

            return event;

        } catch (ResponseStatusException exception) {
            throw exception;

        } catch (RestClientException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Unable to retrieve event information",
                    exception
            );
        }
    }
}
