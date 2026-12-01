package com.yongdrel.payment_proof_service.adapter.in.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
public class ProofReadCredentials {
    private final byte[] legacy;
    private final byte[] paymentMetadata;
    private final byte[] orderReference;

    public ProofReadCredentials(@Value("${app.internal.api-key}") String legacy,
            @Value("${app.internal.payment-metadata-read-api-key:}") String paymentMetadata,
            @Value("${app.internal.order-reference-read-api-key:}") String orderReference) {
        this.legacy = key(legacy);
        this.paymentMetadata = key(paymentMetadata);
        this.orderReference = key(orderReference);
        if (this.legacy == null) {
            throw new IllegalStateException("Proof internal key required");
        }
        if (this.paymentMetadata != null && this.orderReference != null
                && MessageDigest.isEqual(this.paymentMetadata, this.orderReference)) {
            throw new IllegalStateException("Scoped proof credentials must be distinct");
        }
        if (same(this.legacy, this.paymentMetadata) || same(this.legacy, this.orderReference)) {
            throw new IllegalStateException("Scoped proof credentials must differ from the legacy credential");
        }
    }

    public void requireMetadata(String provided) {
        require(provided, paymentMetadata);
    }

    public void requireReference(String provided) {
        require(provided, orderReference);
    }

    private void require(String provided, byte[] scoped) {
        byte[] candidate = key(provided);
        if (!same(legacy, candidate) && !same(scoped, candidate)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid internal credentials");
        }
    }

    private static boolean same(byte[] first, byte[] second) {
        return first != null && second != null && MessageDigest.isEqual(first, second);
    }

    private static byte[] key(String value) {
        return value == null || value.isBlank() ? null : value.getBytes(StandardCharsets.UTF_8);
    }
}
