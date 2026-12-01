package com.yongdrel.payment_proof_service.adapter.out.order;

import com.yongdrel.payment_proof_service.application.port.OrderOwnershipPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Component
public class HttpOrderOwnershipAdapter implements OrderOwnershipPort {
    private final RestClient client;
    private final String key;

    public HttpOrderOwnershipAdapter(RestClient.Builder builder,
            @Value("${app.services.order-url}") String url, @Value("${app.internal.order-api-key}") String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("Order trust key required");
        }
        this.client = builder.clone().baseUrl(url).build();
        this.key = key;
    }

    @Override
    public OrderDetails find(UUID orderId) {
        try {
            return client.get().uri("/internal/orders/{id}/payment-details", orderId)
                    .header("X-Internal-API-Key", key)
                    .retrieve().body(OrderDetails.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Trusted order unavailable");
        }
    }
}
