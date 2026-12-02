package com.yongdrel.order_service.adapter.out.inventory;

import com.yongdrel.order_service.application.port.InventoryPaymentPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

@Component
public class HttpInventoryPaymentAdapter implements InventoryPaymentPort {
    private final RestClient client;
    private final String key;

    public HttpInventoryPaymentAdapter(RestClient.Builder builder,
            @Value("${app.services.inventory-url}") String url,
            @Value("${app.internal.inventory-api-key}") String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("Inventory key required");
        }
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build());
        factory.setReadTimeout(Duration.ofSeconds(2));
        client = builder.clone().baseUrl(url).requestFactory(factory).build();
        this.key = key;
    }

    @Override
    public void confirm(UUID reservationId, UUID tenantId, UUID paymentId) {
        try {
            var response = client.post().uri("/internal/ticket-inventory/reservations/{id}/confirm", reservationId)
                    .header("X-Internal-API-Key", key)
                    .header("X-Tenant-Id", tenantId.toString())
                    .header("X-Payment-Id", paymentId.toString())
                    .retrieve().toBodilessEntity();
            if (response.getStatusCode() != HttpStatus.NO_CONTENT) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Inventory did not acknowledge confirmation");
            }
        } catch (HttpClientErrorException.Gone ex) {
            throw new ResponseStatusException(HttpStatus.GONE, "Reservation expired or was released");
        } catch (HttpClientErrorException.Conflict ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Reservation belongs to a different payment");
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Inventory confirmation is unavailable");
        }
    }

    @Override
    public void holdForReview(UUID reservationId, UUID tenantId) {
        try {
            client.post().uri("/internal/ticket-inventory/reservations/{id}/review-hold", reservationId)
                    .header("X-Internal-API-Key", key)
                    .header("X-Tenant-Id", tenantId.toString())
                    .retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.Gone ex) {
            throw new ResponseStatusException(HttpStatus.GONE, "Reservation expired or was released");
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Inventory review hold is unavailable");
        }
    }

    @Override
    public void release(UUID reservationId, UUID tenantId) {
        client.post().uri("/internal/ticket-inventory/reservations/{id}/release", reservationId)
                .header("X-Internal-API-Key", key)
                .header("X-Tenant-Id", tenantId.toString())
                .retrieve().toBodilessEntity();
    }
}
