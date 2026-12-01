package com.yongdrel.payment_proof_service.adapter.in.web;

import com.yongdrel.payment_proof_service.adapter.out.persistence.PaymentProofEntity;
import com.yongdrel.payment_proof_service.application.service.PaymentProofService;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/internal/payment-proofs")
public class InternalPaymentProofController {
    private final PaymentProofService service;
    private final ProofReadCredentials credentials;

    public InternalPaymentProofController(PaymentProofService service, ProofReadCredentials credentials) {
        this.service = service;
        this.credentials = credentials;
    }

    @GetMapping("/{id}")
    public Metadata get(@PathVariable UUID id,
            @RequestHeader(value = "X-Internal-API-Key", required = false) String provided) {
        credentials.requireMetadata(provided);
        PaymentProofEntity proof = service.verifyMetadata(id);
        return new Metadata(proof.getId(), proof.getOrderId(), proof.getUserId(), proof.getTenantId(),
                proof.getStatus().name(), proof.getChecksum());
    }

    public record Metadata(UUID id, UUID orderId, UUID userId, UUID tenantId, String status, String checksum) {}
}
