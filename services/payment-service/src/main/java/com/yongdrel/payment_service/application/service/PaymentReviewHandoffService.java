package com.yongdrel.payment_service.application.service;

import com.yongdrel.payment_service.adapter.out.persistence.PaymentReviewHandoff.Identifiers;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentReviewHandoffRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentReviewHandoffService {
    private static final int MAX_FAILURES = 8;
    private static final int LEASE_SECONDS = 30;
    private final PaymentReviewHandoffRepository handoffs;

    public PaymentReviewHandoffService(PaymentReviewHandoffRepository handoffs) {
        this.handoffs = handoffs;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<Claim> claim(Instant now) {
        return handoffs.findClaimable(now)
                .map(handoff -> new Claim(handoff.identifiers(), handoff.claim(now.plusSeconds(LEASE_SECONDS))));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void finish(Claim claim, String failure, boolean retryable, Instant now) {
        handoffs.findForUpdate(claim.identifiers().paymentId())
                .filter(handoff -> handoff.heldBy(claim.token()))
                .ifPresent(handoff -> {
                    if (failure == null) {
                        handoff.delivered();
                    } else {
                        handoff.failed(failure, retryable, now, MAX_FAILURES);
                    }
                });
    }

    public record Claim(Identifiers identifiers, UUID token) {}
}
