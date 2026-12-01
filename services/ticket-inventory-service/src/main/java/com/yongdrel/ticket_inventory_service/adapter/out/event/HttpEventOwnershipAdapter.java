package com.yongdrel.ticket_inventory_service.adapter.out.event;

import com.yongdrel.ticket_inventory_service.application.port.EventOwnershipPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

@Component
public class HttpEventOwnershipAdapter implements EventOwnershipPort {
    private final RestClient client; private final String key;
    public HttpEventOwnershipAdapter(RestClient.Builder builder, @Value("${app.services.event-url}") String url,
            @Value("${app.internal.event-api-key}") String key) {
        if(key==null || key.isBlank()) throw new IllegalStateException("Event trust key must be configured");
        client=builder.baseUrl(url).build(); this.key=key;
    }
    @Override
    public Optional<EventInfo> find(UUID eventId) {
        try {
            return Optional.ofNullable(client.get()
                    .uri("/internal/events/{id}", eventId)
                    .header("X-Internal-API-Key", key)
                    .retrieve()
                    .body(EventInfo.class));
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Event not found");
        } catch (RestClientException ex) {
            return Optional.empty();
        }
    }
}
