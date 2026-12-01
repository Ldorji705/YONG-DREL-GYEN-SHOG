package com.yongdrel.payment_service.adapter.in.web;

import com.yongdrel.payment_service.adapter.out.persistence.PaymentReviewHandoff.Identifiers;
import com.yongdrel.payment_service.application.service.PaymentApplicationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

@RestController
@RequestMapping("/internal/payments")
public class PaymentReviewIntentController {
    private final PaymentApplicationService payments;
    private final byte[] key;

    public PaymentReviewIntentController(PaymentApplicationService payments,
            @Value("${app.internal.payment-review-read-api-key:${PAYMENT_REVIEW_READ_API_KEY:}}") String key) {
        this.payments = payments;
        this.key = key.isBlank() ? null : key.getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping("/{id}/review-intent")
    public Identifiers read(@PathVariable UUID id,
            @RequestHeader(value = "X-Internal-API-Key", required = false) String provided) {
        if (key == null || provided == null || !MessageDigest.isEqual(key, provided.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid review intent credentials");
        }
        return payments.committedReviewIntent(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment review intent not found"));
    }
}
