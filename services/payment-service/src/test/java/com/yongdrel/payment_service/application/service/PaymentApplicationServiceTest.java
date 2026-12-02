package com.yongdrel.payment_service.application.service;

import com.yongdrel.payment_service.adapter.out.persistence.PaymentEntity;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentRepository;
import com.yongdrel.payment_service.application.port.OrderServicePort;
import com.yongdrel.payment_service.application.port.TrustedOrder;
import com.yongdrel.payment_service.domain.model.PaymentStatus;
import com.yongdrel.payment_service.dto.PaymentResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentApplicationServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private OrderServicePort orderServicePort;

    @Mock
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

    @InjectMocks
    private PaymentApplicationService paymentService;

    private UUID orderId;
    private UUID eventId;
    private UUID userId;
    private TrustedOrder validOrder;

    @BeforeEach
    void setUp() {
        orderId = UUID.randomUUID();
        eventId = UUID.randomUUID();
        userId = UUID.randomUUID();

        validOrder = new TrustedOrder(
                orderId,
                eventId,
                userId,
                2,
                new BigDecimal("200.00"),
                "BTN",
                "PENDING_PAYMENT", UUID.randomUUID()
        );
    }

    @Test
    void shouldInitiatePaymentSuccessfully() {

        when(paymentRepository.findFirstByOrderIdOrderByAttemptNumberDesc(orderId))
                .thenReturn(Optional.empty());

        when(orderServicePort.getOrder(orderId))
                .thenReturn(validOrder);

        when(paymentRepository.saveAndFlush(any(PaymentEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse response =
                paymentService.initiatePayment(orderId, userId);

        assertNotNull(response.id());
        assertEquals(orderId, response.orderId());
        assertEquals(userId, response.userId());
        assertEquals(new BigDecimal("200.00"), response.amount());
        assertEquals("BTN", response.currency());
        assertEquals(PaymentStatus.PENDING, response.status());

        verify(paymentRepository).saveAndFlush(any(PaymentEntity.class));
    }

    @Test
    void shouldReturnExistingPaymentWithoutCreatingDuplicate() {

        PaymentEntity existing = new PaymentEntity(
                orderId, eventId, userId, 2,
                new BigDecimal("200.00"), "BTN"
        );

        when(paymentRepository.findFirstByOrderIdOrderByAttemptNumberDesc(orderId))
                .thenReturn(Optional.of(existing));

        PaymentResponse response =
                paymentService.initiatePayment(orderId, userId);

        assertEquals(existing.getId(), response.id());

        verify(paymentRepository, never())
                .saveAndFlush(any(PaymentEntity.class));

        verifyNoInteractions(orderServicePort);
    }

    @Test
    void shouldCreateNextAttemptAfterRejectionWhenTrustedOrderStillAwaitsPayment() {
        PaymentEntity rejected = new PaymentEntity(orderId, eventId, userId,
                validOrder.tenantId(), 2, new BigDecimal("200.00"), "BTN");
        rejected.markPendingVerification(UUID.randomUUID());
        rejected.markRejected(UUID.randomUUID(), "Proof unclear");

        when(paymentRepository.findFirstByOrderIdOrderByAttemptNumberDesc(orderId))
                .thenReturn(Optional.of(rejected));
        when(orderServicePort.getOrder(orderId)).thenReturn(validOrder);
        when(paymentRepository.findMaxAttemptNumberByOrderId(orderId)).thenReturn(1);
        when(paymentRepository.saveAndFlush(any(PaymentEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse response = paymentService.initiatePayment(orderId, userId);

        assertEquals(PaymentStatus.PENDING, response.status());
        assertNull(response.rejectionReason());
        var saved = org.mockito.ArgumentCaptor.forClass(PaymentEntity.class);
        verify(paymentRepository).saveAndFlush(saved.capture());
        assertEquals(2, saved.getValue().getAttemptNumber());
        verify(orderServicePort).getOrder(orderId);
    }

    @Test
    void shouldNotRetryTerminalAttemptWhenTrustedOrderNoLongerAwaitsPayment() {
        PaymentEntity rejected = new PaymentEntity(orderId, eventId, userId,
                validOrder.tenantId(), 2, new BigDecimal("200.00"), "BTN");
        rejected.markPendingVerification(UUID.randomUUID());
        rejected.markRejected(UUID.randomUUID(), "Proof unclear");
        TrustedOrder completed = new TrustedOrder(orderId, eventId, userId, 2,
                new BigDecimal("200.00"), "BTN", "COMPLETED", validOrder.tenantId());

        when(paymentRepository.findFirstByOrderIdOrderByAttemptNumberDesc(orderId))
                .thenReturn(Optional.of(rejected));
        when(orderServicePort.getOrder(orderId)).thenReturn(completed);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> paymentService.initiatePayment(orderId, userId));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(paymentRepository, never()).saveAndFlush(any(PaymentEntity.class));
    }

    @Test
    void shouldReturnHistoryOnlyForAuthenticatedBuyerInAttemptOrder() {
        PaymentEntity first = new PaymentEntity(orderId, eventId, userId,
                validOrder.tenantId(), 2, new BigDecimal("200.00"), "BTN", 1);
        first.markPendingVerification(UUID.randomUUID());
        first.markRejected(UUID.randomUUID(), "Proof unclear");
        PaymentEntity second = new PaymentEntity(orderId, eventId, userId,
                validOrder.tenantId(), 2, new BigDecimal("200.00"), "BTN", 2);
        when(paymentRepository.findAllByOrderIdAndUserIdOrderByAttemptNumberAsc(orderId, userId))
                .thenReturn(List.of(first, second));

        List<PaymentResponse> history = paymentService.getPaymentHistoryByOrder(orderId, userId);

        assertEquals(List.of(first.getId(), second.getId()),
                history.stream().map(PaymentResponse::id).toList());
        assertEquals("Proof unclear", history.get(0).rejectionReason());
        assertNull(history.get(1).rejectionReason());
        verify(paymentRepository).findAllByOrderIdAndUserIdOrderByAttemptNumberAsc(orderId, userId);
    }

    @Test
    void shouldRejectPaymentForAnotherUser() {

        TrustedOrder anotherUsersOrder = new TrustedOrder(
                orderId, eventId, UUID.randomUUID(), 2,
                new BigDecimal("200.00"), "BTN",
                "PENDING_PAYMENT", UUID.randomUUID()
        );

        when(paymentRepository.findFirstByOrderIdOrderByAttemptNumberDesc(orderId))
                .thenReturn(Optional.empty());

        when(orderServicePort.getOrder(orderId))
                .thenReturn(anotherUsersOrder);

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> paymentService.initiatePayment(orderId, userId)
                );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());

        verify(paymentRepository, never())
                .saveAndFlush(any(PaymentEntity.class));
    }

    @Test
    void shouldRejectOrderNotAwaitingPayment() {

        TrustedOrder completedOrder = new TrustedOrder(
                orderId, eventId, userId, 2,
                new BigDecimal("200.00"), "BTN",
                "COMPLETED", UUID.randomUUID()
        );

        when(paymentRepository.findFirstByOrderIdOrderByAttemptNumberDesc(orderId))
                .thenReturn(Optional.empty());

        when(orderServicePort.getOrder(orderId))
                .thenReturn(completedOrder);

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> paymentService.initiatePayment(orderId, userId)
                );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());

        verify(paymentRepository, never())
                .saveAndFlush(any(PaymentEntity.class));
    }

    @Test
    void shouldRejectInvalidAmount() {

        TrustedOrder invalidOrder = new TrustedOrder(
                orderId, eventId, userId, 2,
                BigDecimal.ZERO, "BTN",
                "PENDING_PAYMENT", UUID.randomUUID()
        );

        when(paymentRepository.findFirstByOrderIdOrderByAttemptNumberDesc(orderId))
                .thenReturn(Optional.empty());

        when(orderServicePort.getOrder(orderId))
                .thenReturn(invalidOrder);

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> paymentService.initiatePayment(orderId, userId)
                );

        assertEquals(HttpStatus.BAD_GATEWAY, exception.getStatusCode());

        verify(paymentRepository, never())
                .saveAndFlush(any(PaymentEntity.class));
    }

    @Test
    void shouldRejectInvalidQuantity() {

        TrustedOrder invalidOrder = new TrustedOrder(
                orderId, eventId, userId, 101,
                new BigDecimal("200.00"), "BTN",
                "PENDING_PAYMENT", UUID.randomUUID()
        );

        when(paymentRepository.findFirstByOrderIdOrderByAttemptNumberDesc(orderId))
                .thenReturn(Optional.empty());

        when(orderServicePort.getOrder(orderId))
                .thenReturn(invalidOrder);

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> paymentService.initiatePayment(orderId, userId)
                );

        assertEquals(HttpStatus.BAD_GATEWAY, exception.getStatusCode());

        verify(paymentRepository, never())
                .saveAndFlush(any(PaymentEntity.class));
    }

    @Test
    void shouldReturnPaymentToItsOwner() {

        UUID paymentId = UUID.randomUUID();

        PaymentEntity payment = new PaymentEntity(
                orderId, eventId, userId, 2,
                new BigDecimal("200.00"), "BTN"
        );

        when(paymentRepository.findById(paymentId))
                .thenReturn(Optional.of(payment));

        PaymentResponse response =
                paymentService.getPayment(paymentId, userId);

        assertEquals(payment.getId(), response.id());
        assertEquals(userId, response.userId());
    }

    @Test
    void shouldHidePaymentFromAnotherUser() {

        UUID paymentId = UUID.randomUUID();

        PaymentEntity payment = new PaymentEntity(
                orderId, eventId, UUID.randomUUID(), 2,
                new BigDecimal("200.00"), "BTN"
        );

        when(paymentRepository.findById(paymentId))
                .thenReturn(Optional.of(payment));

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> paymentService.getPayment(paymentId, userId)
                );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void shouldRejectInvalidPaymentRequest() {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> paymentService.initiatePayment(null, userId)
                );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());

        verifyNoInteractions(paymentRepository, orderServicePort);
    }
}
