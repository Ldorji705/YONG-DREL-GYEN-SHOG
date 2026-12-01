package com.yongdrel.payment_service.application.service;

import com.yongdrel.payment_service.adapter.out.persistence.ManualPaymentApproval;
import com.yongdrel.payment_service.adapter.out.persistence.ManualPaymentApprovalRepository;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentEntity;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentRepository;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentReviewHandoffRepository;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentReviewHandoff.Identifiers;
import com.yongdrel.payment_service.application.port.OrderPaymentStatePort;
import com.yongdrel.payment_service.application.port.PaymentProofValidationPort;
import com.yongdrel.payment_service.application.port.PaymentProofValidationRequest;
import com.yongdrel.payment_service.domain.model.PaymentStatus;
import com.yongdrel.payment_service.dto.PaymentResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class ManualOrganizerApprovalService {
    private final PaymentRepository payments;
    private final ManualPaymentApprovalRepository approvals;
    private final PaymentReviewHandoffRepository handoffs;
    private final PaymentProofValidationPort proofs;
    private final OrderPaymentStatePort orders;
    private final ManualPaymentVerificationService verification;
    private final TransactionTemplate write;

    public ManualOrganizerApprovalService(PaymentRepository payments, ManualPaymentApprovalRepository approvals,
            PaymentReviewHandoffRepository handoffs, PaymentProofValidationPort proofs, OrderPaymentStatePort orders,
            ManualPaymentVerificationService verification, PlatformTransactionManager transactions) {
        this.payments = payments;
        this.approvals = approvals;
        this.handoffs = handoffs;
        this.proofs = proofs;
        this.orders = orders;
        this.verification = verification;
        write = new TransactionTemplate(transactions);
        write.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public PaymentResponse approve(UUID paymentId, UUID organizerId, boolean transferReceived) {
        if (!transferReceived) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Confirm that you personally verified receipt");
        }
        PaymentEntity payment = payments.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        verification.authorizeOwnership(payment, organizerId, null);

        var existing = approvals.findById(paymentId);
        existing.ifPresent(approval -> requireMatching(approval, payment, organizerId));
        if (existing.isEmpty() && payment.getStatus() == PaymentStatus.PENDING_VERIFICATION) {
            requireAcceptedProof(payment);
        }

        PaymentResponse intent = write.execute(transaction -> {
            PaymentEntity locked = verification.lockedPayment(paymentId);
            requireSamePayment(payment, locked);
            var saved = approvals.findById(paymentId);
            if (saved.isPresent()) {
                requireMatching(saved.get(), locked, organizerId);
                requireEligibleStatus(locked, true);
            } else {
                requireEligibleStatus(locked, false);
                requireDeliveredReview(locked);
                approvals.saveAndFlush(new ManualPaymentApproval(locked, organizerId));
            }
            return PaymentResponse.from(locked);
        });
        if (intent.status() == PaymentStatus.CONFIRMED) {
            return intent;
        }

        // The attestation is durable before this call. A timeout can be retried with the same binding.
        orders.confirmed(payment.getOrderId(), payment.getTenantId(), paymentId);

        return write.execute(transaction -> {
            PaymentEntity locked = verification.lockedPayment(paymentId);
            var recorded = approvals.findById(paymentId)
                    .orElseThrow(() -> conflict("Manual approval intent missing"));
            requireMatching(recorded, locked, organizerId);
            requireEligibleStatus(locked, true);
            if (locked.getStatus() != PaymentStatus.CONFIRMED) {
                locked.markApproved(organizerId);
                verification.createConfirmationOutbox(locked);
            }
            return PaymentResponse.from(locked);
        });
    }

    private void requireAcceptedProof(PaymentEntity payment) {
        if (payment.getPaymentProofId() == null) {
            throw conflict("Payment has no accepted proof");
        }
        var result = proofs.validate(new PaymentProofValidationRequest(payment.getId(), payment.getOrderId(),
                payment.getUserId(), payment.getPaymentProofId(), payment.getTenantId(), true));
        if (result == null || !result.exists() || !result.belongsToStudent() || !result.belongsToPayment()
                || !result.active() || !result.eligibleForReview()) {
            throw conflict("Payment has no accepted proof");
        }
    }

    private void requireDeliveredReview(PaymentEntity payment) {
        var binding = new Identifiers(payment.getOrderId(), payment.getId(), payment.getPaymentProofId(),
                payment.getUserId(), payment.getTenantId());
        if (handoffs.findById(payment.getId()).filter(row -> row.isDelivered() && binding.equals(row.identifiers())).isEmpty()) {
            throw conflict("Matching payment review has not reached the order");
        }
    }

    private static void requireSamePayment(PaymentEntity expected, PaymentEntity actual) {
        if (!expected.getOrderId().equals(actual.getOrderId()) || !expected.getUserId().equals(actual.getUserId())
                || !expected.getTenantId().equals(actual.getTenantId())
                || !expected.getLotteryEventId().equals(actual.getLotteryEventId())
                || !java.util.Objects.equals(expected.getPaymentProofId(), actual.getPaymentProofId())) {
            throw conflict("Payment binding changed");
        }
    }

    private static void requireMatching(ManualPaymentApproval approval, PaymentEntity payment, UUID organizer) {
        if (!approval.matches(payment, organizer)) {
            throw conflict("Payment has a different manual approval");
        }
    }

    private static void requireEligibleStatus(PaymentEntity payment, boolean approvedByThisWorkflow) {
        if (payment.getStatus() != PaymentStatus.PENDING_VERIFICATION
                && !(approvedByThisWorkflow && payment.getStatus() == PaymentStatus.CONFIRMED)) {
            throw conflict("Payment cannot be manually approved in its current state");
        }
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
