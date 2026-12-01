package com.yongdrel.payment_service.application.service;

import com.yongdrel.payment_service.adapter.out.order.OrderReviewHandoffClient;
import com.yongdrel.payment_service.adapter.out.order.OrderReviewHandoffClient.Result;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@ConditionalOnProperty(name = "app.payment-review.worker.enabled", havingValue = "true")
public class PaymentReviewHandoffWorker {
    private static final int MAX_BATCH = 10;
    private final PaymentReviewHandoffService handoffs;
    private final PaymentApplicationService payments;
    private final OrderReviewHandoffClient order;

    public PaymentReviewHandoffWorker(PaymentReviewHandoffService handoffs,
            PaymentApplicationService payments, OrderReviewHandoffClient order) {
        this.handoffs = handoffs;
        this.payments = payments;
        this.order = order;
    }

    @Scheduled(fixedDelayString = "${app.payment-review.worker.delay-ms:5000}")
    public void dispatch() {
        for (int processed = 0; processed < MAX_BATCH; processed++) {
            var candidate = handoffs.claim(Instant.now());
            if (candidate.isEmpty()) {
                return;
            }
            var claim = candidate.get();
            var intent = claim.identifiers();
            // The claim transaction and this read have both finished before the outbound request.
            Result result = payments.committedReviewIntent(intent.paymentId()).filter(intent::equals).isPresent()
                    ? order.submit(intent) : new Result("PAYMENT_REVIEW_INELIGIBLE", false);
            handoffs.finish(claim, result.failureCode(), result.retryable(), Instant.now());
        }
    }
}
