package com.yongdrel.order_service.adapter.out.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

@Component
public class PaymentReviewIntentClient {
    private final RestClient client;
    private final String key;

    public PaymentReviewIntentClient(RestClient.Builder builder,
            @Value("${app.services.payment-url}") String url,
            @Value("${app.internal.payment-review-read-api-key:${PAYMENT_REVIEW_READ_API_KEY:}}") String key) {
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.client = builder.clone().baseUrl(url).requestFactory(factory).build();
        this.key = key;
    }

    public void requireCommittedIntent(UUID orderId, UUID paymentId, UUID proofId, UUID buyerId, UUID tenantId) {
        if (key.isBlank()) {
            throw unavailable();
        }
        ReviewIntent intent;
        try {
            // Payment Step 4A must return only a persisted, validated review handoff.
            intent = client.get().uri("/internal/payments/{id}/review-intent", paymentId)
                    .header("X-Internal-API-Key", key)
                    .retrieve().body(ReviewIntent.class);
        } catch (RestClientException ex) {
            throw unavailable();
        }
        if (intent == null) {
            throw unavailable();
        }
        if (!orderId.equals(intent.orderId()) || !paymentId.equals(intent.paymentId())
                || !proofId.equals(intent.proofId()) || !buyerId.equals(intent.buyerId())
                || !tenantId.equals(intent.tenantId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment review intent does not match");
        }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Trusted payment review intent unavailable");
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ReviewIntent(UUID orderId, UUID paymentId, UUID proofId, UUID buyerId, UUID tenantId) {}
}
