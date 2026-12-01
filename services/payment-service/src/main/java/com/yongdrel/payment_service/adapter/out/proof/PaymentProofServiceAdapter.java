package com.yongdrel.payment_service.adapter.out.proof;

import com.yongdrel.payment_service.application.port.PaymentProofValidationPort;
import com.yongdrel.payment_service.application.port.PaymentProofValidationRequest;
import com.yongdrel.payment_service.application.port.PaymentProofValidationResult;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.server.ResponseStatusException;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import java.util.UUID;

@Component
public class PaymentProofServiceAdapter
        implements PaymentProofValidationPort {

    private final RestClient client;
    private final String apiKey;

    public PaymentProofServiceAdapter(
            RestClient.Builder builder,
            @Value("${app.services.payment-proof-url}") String url,
            @Value("${app.internal.payment-proof-api-key}") String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Payment proof trust key is required");
        }
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        client = builder.clone().baseUrl(url).requestFactory(factory).build();
        this.apiKey = apiKey;
    }

    @Override
    public PaymentProofValidationResult validate(
            PaymentProofValidationRequest request
    ) {
        try {
            ProofMetadata proof = client.get()
                    .uri("/internal/payment-proofs/{id}", request.paymentProofId())
                    .header("X-Internal-API-Key", apiKey)
                    .retrieve()
                    .body(ProofMetadata.class);
            boolean handoff = request.tenantId() != null;
            boolean identity = proof != null && request.paymentProofId().equals(proof.id())
                    && request.orderId().equals(proof.orderId())
                    && (!handoff || request.tenantId().equals(proof.tenantId()));
            boolean eligible = proof != null && (request.requireAccepted()
                    ? "ACCEPTED".equals(proof.status())
                    : "SUBMITTED".equals(proof.status()) || (handoff && "ACCEPTED".equals(proof.status())));
            return new PaymentProofValidationResult(proof != null,
                    proof != null && request.studentId().equals(proof.userId()),
                    identity, eligible, identity && request.paymentId() != null);
        } catch (HttpClientErrorException.NotFound ex) {
            return new PaymentProofValidationResult(false, false, false, false, false);
        } catch (RestClientException ex) {
            if (request.tenantId() != null) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Trusted payment proof unavailable");
            }
            return new PaymentProofValidationResult(false, false, false, false, false);
        }
    }

    private record ProofMetadata(
            UUID id, UUID orderId, UUID userId, UUID tenantId, String status,
            String checksum
    ) {}
}
