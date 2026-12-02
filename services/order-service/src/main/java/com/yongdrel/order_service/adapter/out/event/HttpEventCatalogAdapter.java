package com.yongdrel.order_service.adapter.out.event;

import com.yongdrel.order_service.application.port.EventCatalogPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Component
public class HttpEventCatalogAdapter implements EventCatalogPort {
    private final RestClient client;
    private final String internalApiKey;

    public HttpEventCatalogAdapter(RestClient.Builder builder,
            @Value("${app.services.event-url:${EVENT_SERVICE_URL:http://localhost:8084}}") String url,
            @Value("${app.internal.event-api-key:${EVENT_INTERNAL_API_KEY:}}") String internalApiKey) {
        client = builder.clone().baseUrl(url).build();
        this.internalApiKey = internalApiKey;
    }

    @Override
    public EventDetails event(UUID eventId) {
        if (internalApiKey == null || internalApiKey.isBlank()) {
            throw unavailable();
        }
        try {
            EventInfo event = client.get().uri("/internal/events/{id}", eventId)
                    .header("X-Internal-API-Key", internalApiKey)
                    .retrieve().body(EventInfo.class);
            if (event == null) {
                throw unavailable();
            }
            return new EventDetails(event.id(), event.tenantId(), event.title());
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Trusted event details unavailable");
    }

    private record EventInfo(UUID id, UUID tenantId, String title) {}
}
