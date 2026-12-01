package com.yongdrel.payment_proof_service.adapter.in.web;

import com.yongdrel.payment_proof_service.application.service.PaymentProofService;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/internal/payment-proofs")
public class InternalProofReferenceController {
    private final PaymentProofService service;
    private final ProofReadCredentials credentials;

    public InternalProofReferenceController(PaymentProofService service, ProofReadCredentials credentials) {
        this.service = service;
        this.credentials = credentials;
    }

    @GetMapping("/verify-reference")
    public boolean verify(@RequestParam UUID orderId, @RequestParam UUID tenantId, @RequestParam String reference,
            @RequestHeader(value = "X-Internal-API-Key", required = false) String provided) {
        credentials.requireReference(provided);
        return service.verifyReference(orderId, tenantId, reference);
    }
}
