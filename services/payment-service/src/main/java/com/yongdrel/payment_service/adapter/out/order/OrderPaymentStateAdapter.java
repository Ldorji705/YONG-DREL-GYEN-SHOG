package com.yongdrel.payment_service.adapter.out.order;

import com.yongdrel.payment_service.application.port.OrderPaymentStatePort;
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
public class OrderPaymentStateAdapter implements OrderPaymentStatePort {
    private final RestClient client;
    private final String key;

    public OrderPaymentStateAdapter(RestClient.Builder builder, @Value("${app.services.order-url}") String url,
            @Value("${app.internal.order-api-key}") String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("Order key required");
        }
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        client = builder.clone().baseUrl(url).requestFactory(factory).build();
        this.key = key;
    }

    @Override
    public void confirmed(UUID orderId, UUID tenantId, UUID paymentId) {
        try {
            var response = client.post().uri("/internal/orders/{id}/payment-confirmed", orderId)
                    .header("X-Internal-API-Key", key)
                    .header("X-Tenant-Id", tenantId.toString())
                    .header("X-Payment-Id", paymentId.toString())
                    .retrieve().toBodilessEntity();
            if (response.getStatusCode() != HttpStatus.NO_CONTENT) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Order did not acknowledge confirmation");
            }
        } catch (HttpClientErrorException.Gone ex) {
            throw new ResponseStatusException(HttpStatus.GONE, "Order reservation expired or was released");
        } catch (HttpClientErrorException.Conflict ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order cannot be confirmed with this payment");
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Order confirmation is unavailable");
        }
    }

    @Override
    public void failed(UUID orderId, UUID tenantId) {
        try {
            client.post().uri("/internal/orders/{id}/payment-failed", orderId)
                    .header("X-Internal-API-Key", key)
                    .header("X-Tenant-Id", tenantId.toString())
                    .retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.Conflict ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order cannot be rejected");
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Order rejection is unavailable");
        }
    }
}
