package com.yongdrel.order_service.application.service;

import com.yongdrel.order_service.adapter.out.persistence.OrderEntity;
import com.yongdrel.order_service.adapter.out.payment.PaymentReviewIntentClient;
import com.yongdrel.order_service.adapter.out.persistence.OrderRepository;
import com.yongdrel.order_service.adapter.out.persistence.OutboxRepository;
import com.yongdrel.order_service.application.port.EventCatalogPort;
import com.yongdrel.order_service.application.port.EventCatalogPort.EventDetails;
import com.yongdrel.order_service.application.port.InventoryPaymentPort;
import com.yongdrel.order_service.application.port.PaymentTrustPort;
import com.yongdrel.order_service.application.port.TicketInventoryPort;
import com.yongdrel.order_service.application.port.TicketInventoryPort.Reservation;
import com.yongdrel.order_service.domain.model.OrderStatus;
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
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderApplicationServiceTest {
    @Mock OrderRepository orders;
    @Mock OutboxRepository outbox;
    @Mock TicketInventoryPort inventory;
    @Mock PaymentTrustPort payments;
    @Mock InventoryPaymentPort inventoryPayment;
    @Mock PaymentReviewIntentClient paymentReviewIntent;
    @Mock EventCatalogPort eventCatalog;
    @Mock PlatformTransactionManager transactions;

    private final UUID buyer = UUID.randomUUID();
    private final UUID tenant = UUID.randomUUID();
    private final UUID event = UUID.randomUUID();
    private final UUID reservationId = UUID.randomUUID();
    private OrderApplicationService service;

    @BeforeEach
    void setUp() {
        service = new OrderApplicationService(orders, outbox, inventory, payments, inventoryPayment,
                paymentReviewIntent, eventCatalog, transactions);
    }

    @Test
    void matchingRetryReturnsStoredOrderAndCrossBuyerCannotReadIt() {
        var existing = new OrderEntity(buyer, tenant, event, reservationId);
        when(orders.findByReservationId(reservationId)).thenReturn(Optional.of(existing));

        assertSame(existing, service.create(buyer, reservationId));
        assertStatus(HttpStatus.NOT_FOUND, () -> service.create(UUID.randomUUID(), reservationId));
        verifyNoInteractions(inventory, outbox, transactions);
    }

    @Test
    void rejectsExpiredReleasedAndLegacyUnpricedReservations() {
        when(inventory.reservationForBuyer(reservationId, buyer)).thenReturn(
                reservation(reservationId, buyer, "RESERVED", Instant.now(), BigDecimal.TEN),
                reservation(reservationId, buyer, "RELEASED", Instant.now().plusSeconds(60), BigDecimal.TEN),
                reservation(reservationId, buyer, "RESERVED", Instant.now().plusSeconds(60), null));

        assertStatus(HttpStatus.GONE, () -> service.create(buyer, reservationId));
        assertStatus(HttpStatus.CONFLICT, () -> service.create(buyer, reservationId));
        assertStatus(HttpStatus.CONFLICT, () -> service.create(buyer, reservationId));
        verifyNoInteractions(outbox, transactions);
    }

    @Test
    void rejectsConflictingReservationIdentityAndWrongBuyer() {
        when(inventory.reservationForBuyer(reservationId, buyer)).thenReturn(
                reservation(UUID.randomUUID(), buyer, "RESERVED", Instant.now().plusSeconds(60), BigDecimal.TEN),
                reservation(reservationId, UUID.randomUUID(), "RESERVED", Instant.now().plusSeconds(60), BigDecimal.TEN));

        assertStatus(HttpStatus.CONFLICT, () -> service.create(buyer, reservationId));
        assertStatus(HttpStatus.NOT_FOUND, () -> service.create(buyer, reservationId));
        verifyNoInteractions(outbox, transactions);
    }

    @Test
    void createPersistsTrustedEventTitleAndReservationExpiry() {
        Instant expiresAt = Instant.now().plusSeconds(120);
        when(inventory.reservationForBuyer(reservationId, buyer))
                .thenReturn(reservation(reservationId, buyer, "RESERVED", expiresAt, BigDecimal.TEN));
        when(eventCatalog.event(event)).thenReturn(new EventDetails(event, tenant, "Trusted title"));
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(orders.saveAndFlush(any(OrderEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        OrderEntity created = service.create(buyer, reservationId);

        assertEquals(2, created.getQuantity());
        assertEquals(BigDecimal.TEN, created.getAmount());
        assertEquals("BTN", created.getCurrency());
        assertEquals("Trusted title", created.getEventTitle());
        assertEquals(expiresAt, created.getExpiresAt());
        verify(eventCatalog).event(event);
    }

    @Test
    void tenantSummaryCountsConfirmedQuantityAndAwaitingVerificationOrders() {
        when(orders.sumQuantityByTenantIdAndStatus(tenant, OrderStatus.CONFIRMED)).thenReturn(7L);
        when(orders.countByTenantIdAndStatus(tenant, OrderStatus.AWAITING_VERIFICATION)).thenReturn(2L);

        var summary = service.tenantSummary(tenant);

        assertEquals(new OrderApplicationService.TenantSummary(7, 2), summary);
        verify(orders).sumQuantityByTenantIdAndStatus(tenant, OrderStatus.CONFIRMED);
        verify(orders).countByTenantIdAndStatus(tenant, OrderStatus.AWAITING_VERIFICATION);
    }

    @Test
    void proofAndCancellationVerifyBuyerBeforeContactingDependencies() {
        var order = new OrderEntity(buyer, tenant, event, reservationId);
        when(orders.findForUpdate(order.getId())).thenReturn(Optional.of(order));
        UUID otherBuyer = UUID.randomUUID();

        assertStatus(HttpStatus.NOT_FOUND, () -> service.submitProofForBuyer(order.getId(), otherBuyer, "proof"));
        assertStatus(HttpStatus.NOT_FOUND, () -> service.failForBuyer(order.getId(), otherBuyer));
        verifyNoInteractions(inventory, payments, outbox);
    }

    @Test
    void paymentCallbackAloneConfirmsOrderAndUsesInventory() {
        var order = new OrderEntity(buyer, tenant, event, reservationId);
        when(orders.findForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(orders.findById(order.getId())).thenReturn(Optional.of(order));
        when(payments.verifyProof(order.getId(), tenant, "proof")).thenReturn(true);
        UUID payment = UUID.randomUUID();

        service.submitProofForBuyer(order.getId(), buyer, "proof");
        assertStatus(HttpStatus.CONFLICT, () -> service.submitProofForBuyer(order.getId(), buyer, "other"));
        assertStatus(HttpStatus.CONFLICT, () -> service.confirmedOrder(order.getId(), tenant));
        service.confirmFromPayment(order.getId(), tenant, payment);
        service.confirmFromPayment(order.getId(), tenant, payment);

        assertSame(order, service.confirmedOrder(order.getId(), tenant));
        verify(inventoryPayment, times(1)).confirm(reservationId, tenant, payment);
    }

    @Test
    void repeatedCancellationReleasesInventoryOnce() {
        var order = new OrderEntity(buyer, tenant, event, reservationId);
        when(orders.findForUpdate(order.getId())).thenReturn(Optional.of(order));

        service.failForBuyer(order.getId(), buyer);
        service.failForBuyer(order.getId(), buyer);

        assertEquals(OrderStatus.FAILED, order.getStatus());
        verify(inventory, times(1)).release(reservationId, tenant);
    }

    @Test
    void paymentFailureCannotRejectConfirmedOrder() {
        var order = new OrderEntity(buyer, tenant, event, reservationId);
        order.submitProof("proof");
        order.confirm();
        when(orders.findForUpdate(order.getId())).thenReturn(Optional.of(order));

        assertStatus(HttpStatus.CONFLICT, () -> service.failFromPayment(order.getId(), tenant));

        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
        verifyNoInteractions(inventory, outbox);
    }

    @Test
    void reviewBoundOrderRejectsConflictingPaymentAndDoesNotConfirmExpiredInventory() {
        var order = new OrderEntity(buyer, tenant, event, reservationId);
        UUID payment = UUID.randomUUID();
        order.beginPaymentReview(payment, UUID.randomUUID());
        when(orders.findForUpdate(order.getId())).thenReturn(Optional.of(order));

        assertStatus(HttpStatus.CONFLICT, () -> service.confirmFromPayment(order.getId(), tenant, UUID.randomUUID()));
        verifyNoInteractions(inventoryPayment);
        doThrow(new ResponseStatusException(HttpStatus.GONE))
                .when(inventoryPayment).confirm(reservationId, tenant, payment);
        assertStatus(HttpStatus.GONE, () -> service.confirmFromPayment(order.getId(), tenant, payment));
        assertEquals(OrderStatus.AWAITING_VERIFICATION, order.getStatus());
        verifyNoInteractions(outbox);
    }

    private Reservation reservation(UUID id, UUID owner, String status, Instant expiry, BigDecimal amount) {
        return new Reservation(id, event, tenant, owner, 2, amount, "BTN", status, expiry);
    }

    @Test
    void ordersUnderOrganizerReviewNeverTimeOut() {
        Instant now = Instant.now();
        service.expired(now);
        verify(orders).findTop100ByStatusInAndCreatedAtBeforeOrderByCreatedAtAsc(
                java.util.List.of(OrderStatus.AWAITING_PAYMENT), now.minusSeconds(900));
    }

    private static void assertStatus(HttpStatus expected, Runnable invocation) {
        assertEquals(expected, assertThrows(ResponseStatusException.class, invocation::run).getStatusCode());
    }
}
