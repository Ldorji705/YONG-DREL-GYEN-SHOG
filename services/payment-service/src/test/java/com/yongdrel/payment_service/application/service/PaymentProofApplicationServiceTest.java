package com.yongdrel.payment_service.application.service;

import com.yongdrel.payment_service.adapter.out.persistence.PaymentEntity;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentRepository;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentReviewHandoffRepository;
import com.yongdrel.payment_service.application.port.OrderServicePort;
import com.yongdrel.payment_service.application.port.PaymentProofValidationPort;
import com.yongdrel.payment_service.application.port.PaymentProofValidationRequest;
import com.yongdrel.payment_service.application.port.PaymentProofValidationResult;
import com.yongdrel.payment_service.domain.model.PaymentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentProofApplicationServiceTest {
    @Mock PaymentRepository payments;
    @Mock OrderServicePort orders;
    @Mock PaymentProofValidationPort proofs;
    @Mock PaymentReviewHandoffRepository handoffs;
    @Mock PlatformTransactionManager transactions;
    private final UUID buyer = UUID.randomUUID();
    private final UUID tenant = UUID.randomUUID();
    private final UUID proof = UUID.randomUUID();
    private PaymentEntity payment;
    private PaymentApplicationService service;

    @BeforeEach
    void setUp() {
        payment = new PaymentEntity(UUID.randomUUID(), UUID.randomUUID(), buyer, tenant, 2,
                new BigDecimal("20.00"), "BTN");
        service = new PaymentApplicationService(payments, orders, proofs, handoffs, transactions);
        when(payments.findById(payment.getId())).thenReturn(Optional.of(payment));
    }

    @Test
    void validatesOutsideTransactionAndPersistsHandoffWhilePaymentIsLocked() {
        var request = new PaymentProofValidationRequest(payment.getId(), payment.getOrderId(), buyer, proof, tenant);
        when(proofs.validate(request)).thenReturn(new PaymentProofValidationResult(true, true, true, true, true));
        when(payments.findByIdForProofUpdate(payment.getId())).thenReturn(Optional.of(payment));
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        assertEquals(proof, service.submitPaymentProof(payment.getId(), buyer, proof).paymentProofId());

        var ordered = inOrder(proofs, transactions, payments, handoffs);
        ordered.verify(proofs).validate(request);
        ordered.verify(transactions).getTransaction(any());
        ordered.verify(payments).findByIdForProofUpdate(payment.getId());
        ordered.verify(handoffs).saveAndFlush(argThat(intent -> intent.identifiers().proofId().equals(proof)));
        ordered.verify(transactions).commit(any());
        assertEquals(PaymentStatus.PENDING_VERIFICATION, payment.getStatus());
    }

    @Test
    void exactLegacyReplayDoesNotCreateAnIntentAndConflictingProofFails() {
        payment.markPendingVerification(proof);
        assertEquals(proof, service.submitPaymentProof(payment.getId(), buyer, proof).paymentProofId());
        assertStatus(HttpStatus.CONFLICT,
                () -> service.submitPaymentProof(payment.getId(), buyer, UUID.randomUUID()));
        verifyNoInteractions(proofs, handoffs, transactions);
    }

    @Test
    void deniesAnotherBuyerBeforeVerifyingProof() {
        assertStatus(HttpStatus.NOT_FOUND,
                () -> service.submitPaymentProof(payment.getId(), UUID.randomUUID(), proof));
        verifyNoInteractions(proofs, handoffs, transactions);
    }

    @Test
    void invalidProofOrTenantDoesNotCreateIntent() {
        when(proofs.validate(any())).thenReturn(new PaymentProofValidationResult(true, true, false, true, false));
        assertStatus(HttpStatus.CONFLICT, () -> service.submitPaymentProof(payment.getId(), buyer, proof));
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        verifyNoInteractions(handoffs, transactions);
    }

    @Test
    void terminalPaymentDoesNotAcceptProof() {
        payment.markPendingVerification(proof);
        payment.markRejected(UUID.randomUUID(), "test");
        assertStatus(HttpStatus.CONFLICT, () -> service.submitPaymentProof(payment.getId(), buyer, proof));
        verifyNoInteractions(proofs, handoffs, transactions);
    }

    private static void assertStatus(HttpStatus status, Runnable action) {
        assertEquals(status, assertThrows(ResponseStatusException.class, action::run).getStatusCode());
    }
}
