package com.yongdrel.notification.adapter.in.messaging.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Published by the payment service after a proof submission, approval or rejection commits. */
public record PaymentNotificationEvent(UUID notificationId, String type, UUID paymentId, UUID orderId,
        UUID lotteryEventId, UUID buyerId, Integer quantity, BigDecimal amount, String currency,
        String reason, Instant occurredAt) {}
