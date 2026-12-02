package com.yongdrel.payment_service.application.service;

import com.yongdrel.payment_service.adapter.out.persistence.PaymentEntity;
import com.yongdrel.payment_service.adapter.out.persistence.ManualPaymentApprovalRepository;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentOutboxEntity;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentOutboxRepository;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentRepository;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentReviewHandoffRepository;
import com.yongdrel.payment_service.application.port.*;
import com.yongdrel.payment_service.domain.model.PaymentStatus;
import com.yongdrel.payment_service.dto.PaymentConfirmationEvent;
import com.yongdrel.payment_service.dto.PaymentResponse;

import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.time.Instant;
import java.util.UUID;

@Service
public class ManualPaymentVerificationService {

    private static final String CONFIRMED_EVENT = "payment.confirmed";

    private final PaymentRepository paymentRepository;
    private final PaymentOutboxRepository outboxRepository;
    private final PaymentProofValidationPort proofValidationPort;
    private final EventOwnershipVerificationPort ownershipPort;
    private final BankTransactionVerificationPort bankVerificationPort;
    private final OrderPaymentStatePort orderStatePort;
    private final ObjectMapper objectMapper;
    private final PaymentReviewHandoffRepository reviewHandoffs;
    private final ManualPaymentApprovalRepository manualApprovals;

    public ManualPaymentVerificationService(
            PaymentRepository paymentRepository,
            PaymentOutboxRepository outboxRepository,
            PaymentProofValidationPort proofValidationPort,
            EventOwnershipVerificationPort ownershipPort,
            BankTransactionVerificationPort bankVerificationPort,
            ObjectMapper objectMapper
    ) {
        this(paymentRepository, outboxRepository, proofValidationPort,
                ownershipPort, bankVerificationPort, objectMapper, null, null, null);
    }

    @Autowired
    public ManualPaymentVerificationService(
            PaymentRepository paymentRepository,
            PaymentOutboxRepository outboxRepository,
            PaymentProofValidationPort proofValidationPort,
            EventOwnershipVerificationPort ownershipPort,
            BankTransactionVerificationPort bankVerificationPort,
            ObjectMapper objectMapper,
            OrderPaymentStatePort orderStatePort,
            PaymentReviewHandoffRepository reviewHandoffs,
            ManualPaymentApprovalRepository manualApprovals
    ) {
        this.paymentRepository = paymentRepository;
        this.outboxRepository = outboxRepository;
        this.proofValidationPort = proofValidationPort;
        this.ownershipPort = ownershipPort;
        this.bankVerificationPort = bankVerificationPort;
        this.objectMapper = objectMapper;
        this.orderStatePort = orderStatePort;
        this.reviewHandoffs = reviewHandoffs;
        this.manualApprovals = manualApprovals;
    }

    @Transactional
    public PaymentResponse approve(UUID paymentId, UUID organizerId) {
        return approve(paymentId, organizerId, null);
    }

    @Transactional
    public PaymentResponse approve(
            UUID paymentId,
            UUID organizerId,
            UUID tenantId
    ) {
        PaymentEntity payment = lockedPayment(paymentId);
        authorizeOwnership(payment, organizerId, tenantId);
        requireLegacyDecisionFlow(payment);

        if (payment.getStatus() == PaymentStatus.CONFIRMED) {
            if (organizerId.equals(payment.getVerifiedBy())) {
                return PaymentResponse.from(payment);
            }
            throw conflict("Payment was approved by another organizer");
        }

        requirePendingVerification(payment);
        validateProof(payment);

        if (!bankVerificationPort.verify(
                new BankTransactionVerificationRequest(
                        payment.getId(),
                        payment.getOrderId(),
                        payment.getPaymentProofId(),
                        organizerId
                )
        )) {
            throw conflict("Bank transaction could not be verified");
        }

        if (orderStatePort != null && paymentTenant(payment) == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Trusted order transition unavailable");
        }
        if (orderStatePort != null) {
            orderStatePort.confirmed(payment.getOrderId(), paymentTenant(payment),
                    payment.getId());
        }
        payment.markApproved(organizerId);
        createConfirmationOutbox(payment);
        return PaymentResponse.from(paymentRepository.save(payment));
    }

    @Transactional
    public PaymentResponse reject(
            UUID paymentId,
            UUID organizerId,
            String reason
    ) {
        return reject(paymentId, organizerId, null, reason);
    }

    @Transactional
    public PaymentResponse reject(
            UUID paymentId,
            UUID organizerId,
            UUID tenantId,
            String reason
    ) {
        PaymentEntity payment = lockedPayment(paymentId);
        authorizeOwnership(payment, organizerId, tenantId);

        if (payment.getStatus() == PaymentStatus.REJECTED
                && organizerId.equals(payment.getVerifiedBy())
                && reason != null
                && reason.trim().equals(payment.getRejectionReason())) {
            return PaymentResponse.from(payment);
        }

        requirePendingVerification(payment);
        requireReviewDeliveredForRejection(payment);
        if (manualApprovals != null && manualApprovals.existsById(paymentId)) {
            throw conflict("Payment already has a manual approval decision");
        }

        if (reason == null || reason.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Rejection reason is required"
            );
        }

        if (orderStatePort != null && paymentTenant(payment) == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Trusted order transition unavailable");
        }
        if (orderStatePort != null) {
            orderStatePort.failed(payment.getOrderId(), paymentTenant(payment));
        } else if (reviewHandoffs != null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Trusted order transition unavailable");
        }
        payment.markRejected(organizerId, reason.trim());
        PaymentEntity rejected = paymentRepository.save(payment);
        notifyAfterCommit(com.yongdrel.payment_service.messaging.notification.PaymentNotificationPublisher.Type.REJECTED, rejected);
        return PaymentResponse.from(rejected);
    }

    private void requireReviewDeliveredForRejection(PaymentEntity payment) {
        if (reviewHandoffs != null && reviewHandoffs.findById(payment.getId())
                .filter(handoff -> !handoff.isDelivered()).isPresent()) {
            throw conflict("Order has not received the payment review");
        }
    }

    private void requireLegacyDecisionFlow(PaymentEntity payment) {
        if (reviewHandoffs != null && reviewHandoffs.existsById(payment.getId())) {
            throw conflict("Payment decisions are unavailable for this review flow");
        }
    }

    private UUID paymentTenant(PaymentEntity payment) {
        return payment.getTenantId();
    }

    PaymentEntity lockedPayment(UUID paymentId) {
        if (paymentId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Payment ID is required"
            );
        }

        return paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Payment not found"
                ));
    }

    public PaymentResponse readForOrganizer(UUID orderId, UUID organizerId) {
        PaymentEntity payment = paymentRepository.findFirstByOrderIdOrderByAttemptNumberDesc(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        authorizeOwnership(payment, organizerId, null);
        return PaymentResponse.from(payment);
    }

    void authorizeOwnership(
            PaymentEntity payment,
            UUID organizerId,
            UUID tenantId
    ) {
        UUID storedTenantId = payment.getTenantId();
        if (organizerId == null || storedTenantId == null
                || (tenantId != null && !storedTenantId.equals(tenantId))
                || !ownershipPort.ownsEvent(
                        new EventOwnershipVerificationRequest(
                                payment.getLotteryEventId(),
                                organizerId,
                                storedTenantId
                        ))) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Organizer is not authorized for this event"
            );
        }
    }

    private void requirePendingVerification(PaymentEntity payment) {
        if (payment.getStatus() != PaymentStatus.PENDING_VERIFICATION) {
            throw conflict("Payment is not awaiting verification");
        }
    }

    private void validateProof(PaymentEntity payment) {
        if (payment.getPaymentProofId() == null) {
            throw conflict("Payment has no validated proof");
        }

        PaymentProofValidationResult result =
                proofValidationPort.validate(
                        new PaymentProofValidationRequest(
                                payment.getId(),
                                payment.getOrderId(),
                                payment.getUserId(),
                                payment.getPaymentProofId()
                        )
                );

        if (result == null
                || !result.exists()
                || !result.belongsToStudent()
                || !result.belongsToPayment()
                || !result.active()
                || !result.eligibleForReview()) {
            throw conflict("Payment proof is not valid for approval");
        }
    }

    void createConfirmationOutbox(PaymentEntity payment) {
        // Both approval paths create the confirmation outbox inside the approval transaction.
        notifyAfterCommit(com.yongdrel.payment_service.messaging.notification.PaymentNotificationPublisher.Type.APPROVED, payment);
        PaymentConfirmationEvent event = new PaymentConfirmationEvent(
                UUID.randomUUID(),
                payment.getId(),
                payment.getOrderId(),
                payment.getLotteryEventId(),
                payment.getUserId(),
                payment.getQuantity(),
                Instant.now()
        );

        try {
            outboxRepository.save(new PaymentOutboxEntity(
                    payment.getId(),
                    CONFIRMED_EVENT,
                    objectMapper.writeValueAsString(event)
            ));
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Failed to serialize payment confirmation event",
                    exception
            );
        }
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
    private com.yongdrel.payment_service.messaging.notification.PaymentNotificationPublisher notifications;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setNotifications(com.yongdrel.payment_service.messaging.notification.PaymentNotificationPublisher notifications) {
        this.notifications = notifications;
    }

    private void notifyAfterCommit(com.yongdrel.payment_service.messaging.notification.PaymentNotificationPublisher.Type type,
            PaymentEntity payment) {
        if (notifications != null) notifications.afterCommit(type, payment);
    }

}
