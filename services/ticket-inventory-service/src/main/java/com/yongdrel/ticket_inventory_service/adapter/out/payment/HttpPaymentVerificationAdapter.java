package com.yongdrel.ticket_inventory_service.adapter.out.payment;

import com.yongdrel.ticket_inventory_service.application.port.PaymentVerificationPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

@Component
public class HttpPaymentVerificationAdapter implements PaymentVerificationPort {
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(3);
    private final RestClient client; private final String key;
    public HttpPaymentVerificationAdapter(RestClient.Builder builder, @Value("${app.services.payment-url}") String url,
            @Value("${app.internal.payment-api-key}") String key) {
        if(key==null || key.isBlank()) throw new IllegalStateException("Payment trust key must be configured");
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        requestFactory.setReadTimeout(READ_TIMEOUT);
        client = builder.clone().baseUrl(url).requestFactory(requestFactory).build();
        this.key = key;
    }
    @Override public boolean verify(UUID paymentId, UUID reservationId, UUID tenantId) {
        try {
            Verification v=client.get().uri(uri->uri.path("/internal/payments/{id}/verification").build(paymentId))
                    .header("X-Internal-API-Key",key).retrieve().body(Verification.class);
            return v!=null && v.verified() && paymentId.equals(v.paymentId()) && reservationId.equals(v.reservationId())
                    && tenantId.equals(v.tenantId());
        } catch (RestClientException ex) { return false; }
    }
    private record Verification(UUID paymentId, UUID reservationId, UUID tenantId, boolean verified) {}
}
