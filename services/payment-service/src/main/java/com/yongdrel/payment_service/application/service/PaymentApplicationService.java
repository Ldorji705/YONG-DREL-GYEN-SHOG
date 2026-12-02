package com.yongdrel.payment_service.application.service;

import com.yongdrel.payment_service.adapter.out.persistence.PaymentEntity;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentRepository;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentReviewHandoff;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentReviewHandoff.Identifiers;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentReviewHandoffRepository;
import com.yongdrel.payment_service.application.port.OrderServicePort;
import com.yongdrel.payment_service.application.port.PaymentProofValidationPort;
import com.yongdrel.payment_service.application.port.PaymentProofValidationRequest;
import com.yongdrel.payment_service.application.port.PaymentProofValidationResult;
import com.yongdrel.payment_service.domain.model.PaymentStatus;
import com.yongdrel.payment_service.application.port.TrustedOrder;
import com.yongdrel.payment_service.dto.PaymentResponse;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentApplicationService {

    private final PaymentRepository paymentRepository;
    private final OrderServicePort orderServicePort;
    private final PaymentProofValidationPort paymentProofValidationPort;
    private final PaymentReviewHandoffRepository handoffs;
    private final TransactionTemplate attachmentTransaction;

    public PaymentApplicationService(
            PaymentRepository paymentRepository,
            OrderServicePort orderServicePort,
            PaymentProofValidationPort paymentProofValidationPort,
            PaymentReviewHandoffRepository handoffs,
            PlatformTransactionManager transactionManager
    ) {
        this.paymentRepository = paymentRepository;
        this.orderServicePort = orderServicePort;
        this.paymentProofValidationPort = paymentProofValidationPort;
        this.handoffs = handoffs;
        attachmentTransaction = new TransactionTemplate(transactionManager);
        attachmentTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    private static boolean isRetryable(PaymentStatus status) {
        return status == PaymentStatus.FAILED
                || status == PaymentStatus.CANCELLED
                || status == PaymentStatus.REJECTED;
    }

    public PaymentResponse initiatePayment(
            UUID orderId,
            UUID authenticatedUserId
    ) {
        if (orderId == null || authenticatedUserId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid payment request"
            );
        }

        Optional<PaymentEntity> existing =
                paymentRepository.findFirstByOrderIdOrderByAttemptNumberDesc(orderId);

        if (existing.isPresent()) {
            PaymentEntity payment = existing.get();
            requireBuyer(payment, authenticatedUserId);
            if (!isRetryable(payment.getStatus())) {
                return PaymentResponse.from(payment);
            }
        }

        TrustedOrder order = trustedAwaitingOrder(orderId, authenticatedUserId);
        if (existing.isPresent() && !matchesOrder(existing.get(), order)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment order information conflicts");
        }

        PaymentEntity payment = new PaymentEntity(
                order.orderId(),
                order.lotteryEventId(),
                order.userId(), order.tenantId(),
                order.quantity(),
                order.amount(),
                order.currency(),
                paymentRepository.findMaxAttemptNumberByOrderId(orderId) + 1
        );

        try {
            return PaymentResponse.from(paymentRepository.saveAndFlush(payment));
        } catch (DataIntegrityViolationException ex) {
            if (!violated(ex, "uk_payment_order_attempt")) {
                throw ex;
            }
            PaymentEntity winner = paymentRepository.findFirstByOrderIdOrderByAttemptNumberDesc(orderId)
                    .orElseThrow(() -> ex);
            requireBuyer(winner, authenticatedUserId);
            if (!matchesOrder(winner, order)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment order information conflicts");
            }
            return PaymentResponse.from(winner);
        }
    }

    private TrustedOrder trustedAwaitingOrder(UUID orderId, UUID authenticatedUserId) {
        TrustedOrder order = orderServicePort.getOrder(orderId);
        if (order == null
                || order.orderId() == null
                || !orderId.equals(order.orderId())
                || order.lotteryEventId() == null
                || order.userId() == null
                || order.tenantId() == null
                || order.quantity() == null
                || order.amount() == null
                || order.currency() == null
                || order.status() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Invalid order information"
            );
        }

        if (!order.userId().equals(authenticatedUserId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Order not found"
            );
        }

        if (!"PENDING_PAYMENT".equals(order.status())
                && !"AWAITING_PAYMENT".equals(order.status())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Order is not awaiting payment"
            );
        }

        if (order.quantity() < 1
                || order.quantity() > 100
                || order.amount().compareTo(BigDecimal.ZERO) <= 0
                || order.amount().scale() > 2
                || !order.currency().matches("[A-Z]{3}")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Invalid order pricing or quantity"
            );
        }
        return order;
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayment(
            UUID paymentId,
            UUID authenticatedUserId
    ) {
        PaymentEntity payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Payment not found"
                ));

        if (!payment.getUserId().equals(authenticatedUserId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Payment not found"
            );
        }

        return PaymentResponse.from(payment);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPaymentByOrder(
            UUID orderId,
            UUID authenticatedUserId
    ) {
        PaymentEntity payment = paymentRepository.findFirstByOrderIdAndUserIdOrderByAttemptNumberDesc(
                        orderId, authenticatedUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Payment not found"
                ));

        return PaymentResponse.from(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getPaymentHistoryByOrder(UUID orderId, UUID authenticatedUserId) {
        List<PaymentEntity> attempts = paymentRepository
                .findAllByOrderIdAndUserIdOrderByAttemptNumberAsc(orderId, authenticatedUserId);
        if (attempts.isEmpty()) {
            throw paymentNotFound();
        }
        return attempts.stream().map(PaymentResponse::from).toList();
    }

    public PaymentResponse submitPaymentProof(UUID paymentId, UUID authenticatedUserId, UUID paymentProofId) {
        if (paymentId == null || authenticatedUserId == null || paymentProofId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid payment proof request");
        }

        PaymentEntity payment = requireBuyer(paymentRepository.findById(paymentId)
                .orElseThrow(PaymentApplicationService::paymentNotFound), authenticatedUserId);
        if (proofReplay(payment, paymentProofId)) {
            return PaymentResponse.from(payment);
        }
        if (payment.getTenantId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment has no trusted tenant");
        }

        PaymentProofValidationResult validation = paymentProofValidationPort.validate(
                new PaymentProofValidationRequest(paymentId, payment.getOrderId(), authenticatedUserId,
                        paymentProofId, payment.getTenantId()));
        if (validation == null || !validation.exists() || !validation.belongsToStudent()
                || !validation.belongsToPayment() || !validation.active() || !validation.eligibleForReview()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment proof is not valid for this payment");
        }

        try {
            return attachmentTransaction.execute(transaction -> {
                PaymentEntity locked = requireBuyer(paymentRepository.findByIdForProofUpdate(paymentId)
                        .orElseThrow(PaymentApplicationService::paymentNotFound), authenticatedUserId);
                if (!proofReplay(locked, paymentProofId)) {
                    if (!payment.getOrderId().equals(locked.getOrderId())
                            || !payment.getTenantId().equals(locked.getTenantId())) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment identity changed");
                    }
                    locked.markPendingVerification(paymentProofId);
                    handoffs.saveAndFlush(new PaymentReviewHandoff(locked, paymentProofId, Instant.now()));
                    notifyAfterCommit(com.yongdrel.payment_service.messaging.notification.PaymentNotificationPublisher.Type.PROOF_SUBMITTED, locked);
                }
                return PaymentResponse.from(locked);
            });
        } catch (DataIntegrityViolationException ex) {
            if (violated(ex, "uk_review_proof")) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Proof already bound to payment");
            }
            throw ex;
        }
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public Optional<Identifiers> committedReviewIntent(UUID paymentId) {
        return handoffs.findById(paymentId)
                .filter(PaymentReviewHandoff::readable)
                .map(PaymentReviewHandoff::identifiers)
                .filter(intent -> paymentRepository.findById(paymentId)
                        .filter(payment -> payment.getStatus() == PaymentStatus.PENDING_VERIFICATION)
                        .filter(payment -> intent.orderId().equals(payment.getOrderId())
                                && intent.proofId().equals(payment.getPaymentProofId())
                                && intent.buyerId().equals(payment.getUserId())
                                && intent.tenantId().equals(payment.getTenantId()))
                        .isPresent());
    }

    private static boolean proofReplay(PaymentEntity payment, UUID proofId) {
        if (payment.getStatus() == PaymentStatus.PENDING_VERIFICATION) {
            if (!proofId.equals(payment.getPaymentProofId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment already has a different proof");
            }
            // A legacy payment with no intent is never enrolled by a retry.
            return true;
        }
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment cannot accept proof in its current state");
        }
        return false;
    }

    private static boolean matchesOrder(PaymentEntity payment, TrustedOrder order) {
        return Objects.equals(payment.getTenantId(), order.tenantId())
                && Objects.equals(payment.getLotteryEventId(), order.lotteryEventId())
                && Objects.equals(payment.getQuantity(), order.quantity())
                && payment.getAmount().compareTo(order.amount()) == 0
                && Objects.equals(payment.getCurrency(), order.currency());
    }

    private static boolean violated(DataIntegrityViolationException ex, String name) {
        return ex.getCause() instanceof ConstraintViolationException violation
                && violation.getConstraintName() != null
                && (violation.getConstraintName().equals(name) || violation.getConstraintName().endsWith("." + name));
    }

    private static PaymentEntity requireBuyer(PaymentEntity payment, UUID buyer) {
        if (!buyer.equals(payment.getUserId())) {
            throw paymentNotFound();
        }
        return payment;
    }

    private static ResponseStatusException paymentNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found");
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
