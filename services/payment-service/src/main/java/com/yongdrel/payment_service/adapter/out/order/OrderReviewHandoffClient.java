package com.yongdrel.payment_service.adapter.out.order;

import com.yongdrel.payment_service.adapter.out.persistence.PaymentReviewHandoff.Identifiers;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

@Component
public class OrderReviewHandoffClient {
    private final RestClient client;
    private final String key;

    public OrderReviewHandoffClient(RestClient.Builder builder,
            @Value("${app.services.order-url}") String url,
            @Value("${app.internal.order-api-key}") String key) {
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        this.client = builder.clone().baseUrl(url).requestFactory(requestFactory).build();
        this.key = key;
    }

    public Result submit(Identifiers intent) {
        if (key.isBlank()) {
            return new Result("ORDER_AUTH_CONFIGURATION", false);
        }
        try {
            var response = client.post().uri("/internal/orders/{id}/payment-review", intent.orderId())
                    .header("X-Internal-API-Key", key)
                    .body(new ReviewRequest(intent.paymentId(), intent.proofId(), intent.buyerId(), intent.tenantId()))
                    .retrieve().toBodilessEntity();
            return response.getStatusCode().value() == 204
                    ? new Result(null, false) : new Result("ORDER_RESPONSE_CONTRACT", false);
        } catch (ResourceAccessException ex) {
            return new Result("ORDER_TIMEOUT_OR_CONNECTION", true);
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            return new Result("ORDER_HTTP_" + status, status == 408 || status == 429 || status >= 500);
        } catch (RestClientException ex) {
            return new Result("ORDER_HTTP_CLIENT_ERROR", false);
        }
    }

    private record ReviewRequest(UUID paymentId, UUID proofId, UUID buyerId, UUID tenantId) {}

    public record Result(String failureCode, boolean retryable) {}
}
