package com.yongdrel.payment_service.dto;

import java.time.Instant;
import java.util.UUID;

public record PaymentConfirmationEvent(
        UUID eventId,
        UUID paymentId,
        UUID orderId,
        UUID lotteryEventId,
        UUID userId,
        int quantity,
        Instant confirmedAt
) {}
