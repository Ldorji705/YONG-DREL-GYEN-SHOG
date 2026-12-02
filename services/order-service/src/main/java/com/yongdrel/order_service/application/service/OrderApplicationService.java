package com.yongdrel.order_service.application.service;

import com.yongdrel.order_service.adapter.in.web.InternalOrderController.PaymentDetails;
import com.yongdrel.order_service.adapter.out.payment.PaymentReviewIntentClient;
import com.yongdrel.order_service.adapter.out.persistence.OrderEntity;
import com.yongdrel.order_service.adapter.out.persistence.OrderRepository;
import com.yongdrel.order_service.adapter.out.persistence.OutboxEventEntity;
import com.yongdrel.order_service.adapter.out.persistence.OutboxRepository;
import com.yongdrel.order_service.application.port.InventoryPaymentPort;
import com.yongdrel.order_service.application.port.EventCatalogPort;
import com.yongdrel.order_service.application.port.EventCatalogPort.EventDetails;
import com.yongdrel.order_service.application.port.PaymentTrustPort;
import com.yongdrel.order_service.application.port.TicketInventoryPort;
import com.yongdrel.order_service.application.port.TicketInventoryPort.Reservation;
import com.yongdrel.order_service.domain.model.OrderStatus;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.RoundingMode;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;

@Service
public class OrderApplicationService {
    private final OrderRepository orders;
    private final OutboxRepository outbox;
    private final TicketInventoryPort inventory;
    private final PaymentTrustPort payments;
    private final InventoryPaymentPort inventoryPayment;
    private final EventCatalogPort eventCatalog;
    private final PaymentReviewIntentClient paymentReviewIntent;
    private final TransactionTemplate writeTransaction;

    public OrderApplicationService(OrderRepository orders, OutboxRepository outbox, TicketInventoryPort inventory,
            PaymentTrustPort payments, InventoryPaymentPort inventoryPayment,
            PaymentReviewIntentClient paymentReviewIntent, EventCatalogPort eventCatalog,
            PlatformTransactionManager transactionManager) {
        this.orders = orders;
        this.outbox = outbox;
        this.inventory = inventory;
        this.payments = payments;
        this.inventoryPayment = inventoryPayment;
        this.eventCatalog = eventCatalog;
        this.paymentReviewIntent = paymentReviewIntent;
        writeTransaction = new TransactionTemplate(transactionManager);
        writeTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public OrderEntity create(UUID buyerId, UUID reservationId) {
        if (reservationId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reservation ID is required");
        }
        var existing = orders.findByReservationId(reservationId);
        if (existing.isPresent()) {
            return requireBuyer(existing.get(), buyerId);
        }

        Reservation reservation = inventory.reservationForBuyer(reservationId, buyerId);
        validateReservation(reservation, reservationId, buyerId);
        EventDetails event = eventCatalog.event(reservation.eventId());
        if (event == null || !reservation.eventId().equals(event.eventId())
                || !reservation.tenantId().equals(event.tenantId())
                || event.title() == null || event.title().isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Trusted event details unavailable");
        }

        try {
            return writeTransaction.execute(transaction -> {
                requireUnexpired(reservation);
                OrderEntity created = orders.saveAndFlush(new OrderEntity(buyerId, reservation.tenantId(),
                        reservation.eventId(), reservationId, reservation.quantity(),
                        reservation.amount(), reservation.currency(), event.title(), reservation.expiresAt()));
                requireUnexpired(reservation);
                event(created, "ORDER_CREATED");
                return created;
            });
        } catch (DataIntegrityViolationException ex) {
            if (!(ex.getCause() instanceof ConstraintViolationException violation)
                    || violation.getConstraintName() == null
                    || !(violation.getConstraintName().equals("uk_order_reservation")
                    || violation.getConstraintName().endsWith(".uk_order_reservation"))) {
                throw ex;
            }
            // Reload only after the failed transaction has rolled back.
            return requireBuyer(orders.findByReservationId(reservationId)
                    .orElseThrow(OrderApplicationService::orderNotFound), buyerId);
        }
    }

    private static void validateReservation(Reservation reservation, UUID reservationId, UUID buyerId) {
        if (reservation == null || reservation.tenantId() == null || reservation.eventId() == null
                || reservation.status() == null || reservation.expiresAt() == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Trusted reservation unavailable");
        }
        if (!buyerId.equals(reservation.buyerId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation not found");
        }
        if (!reservationId.equals(reservation.reservationId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Reservation identity mismatch");
        }
        if (!"RESERVED".equals(reservation.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Reservation is not active");
        }
        requireUnexpired(reservation);
        if (reservation.amount() == null || reservation.currency() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Reservation has no price snapshot");
        }
        if (reservation.quantity() < 1 || reservation.amount().signum() <= 0
                || !reservation.currency().matches("[A-Z]{3}")) {
            throw invalidPrice();
        }
        try {
            int digits = Currency.getInstance(reservation.currency()).getDefaultFractionDigits();
            if (digits < 0 || reservation.amount().setScale(digits, RoundingMode.UNNECESSARY)
                    .setScale(2, RoundingMode.UNNECESSARY).precision() > 15) {
                throw invalidPrice();
            }
        } catch (IllegalArgumentException | ArithmeticException ex) {
            throw invalidPrice();
        }
    }

    private static ResponseStatusException invalidPrice() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Invalid reservation pricing or quantity");
    }

    private static void requireUnexpired(Reservation reservation) {
        if (!reservation.expiresAt().isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Reservation expired");
        }
    }

    @Transactional
    public OrderEntity submitProofForBuyer(UUID id, UUID buyerId, String reference) {
        OrderEntity order = requireBuyer(lockOrder(id), buyerId);
        if (order.getStatus() == OrderStatus.AWAITING_VERIFICATION) {
            if (reference != null && reference.equals(order.getPaymentProofReference())) {
                return order;
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order already has a different proof");
        }
        if (order.getStatus() != OrderStatus.AWAITING_PAYMENT || reference == null || reference.isBlank()
                || !payments.verifyProof(id, order.getTenantId(), reference)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Untrusted payment proof");
        }
        order.submitProof(reference);
        event(order, "ORDER_PAYMENT_SUBMITTED");
        return order;
    }

    public void receivePaymentReview(UUID id, UUID paymentId, UUID proofId, UUID buyerId, UUID tenantId) {
        OrderEntity order = requireTenant(requireBuyer(findOrder(id), buyerId), tenantId);
        if (isReviewReplay(order, paymentId, proofId)) {
            return;
        }
        requireReviewEligible(order);

        paymentReviewIntent.requireCommittedIntent(id, paymentId, proofId, buyerId, tenantId);
        // Keep the tickets held until the organizer approves or rejects; idempotent on retries.
        inventoryPayment.holdForReview(order.getReservationId(), tenantId);

        writeTransaction.executeWithoutResult(transaction -> {
            OrderEntity locked = requireTenant(requireBuyer(lockOrder(id), buyerId), tenantId);
            if (!isReviewReplay(locked, paymentId, proofId)) {
                requireReviewEligible(locked);
                locked.beginPaymentReview(paymentId, proofId);
                event(locked, "ORDER_PAYMENT_SUBMITTED");
            }
        });
    }

    private static boolean isReviewReplay(OrderEntity order, UUID paymentId, UUID proofId) {
        if (order.getReviewPaymentId() == null && order.getReviewProofId() == null) {
            return false;
        }
        if (!paymentId.equals(order.getReviewPaymentId()) || !proofId.equals(order.getReviewProofId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order already has a different payment review");
        }
        return true;
    }

    private static void requireReviewEligible(OrderEntity order) {
        if (order.getStatus() != OrderStatus.AWAITING_PAYMENT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order cannot enter payment review");
        }
    }

    @Transactional
    public void failForBuyer(UUID id, UUID buyerId) {
        failOrder(requireBuyer(lockOrder(id), buyerId));
    }

    @Transactional
    public void fail(UUID id, UUID tenantId) {
        failOrder(requireTenant(lockOrder(id), tenantId));
    }

    private void failOrder(OrderEntity order) {
        if (order.getStatus() == OrderStatus.CONFIRMED || order.getStatus() == OrderStatus.FAILED) {
            return;
        }
        inventory.release(order.getReservationId(), order.getTenantId());
        order.fail();
        event(order, "ORDER_FAILED");
    }

    @Transactional
    public void confirmFromPayment(UUID id, UUID tenant, UUID payment) {
        OrderEntity order = requireTenant(lockOrder(id), tenant);
        if (order.getReviewPaymentId() != null && !order.getReviewPaymentId().equals(payment)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order belongs to a different payment");
        }
        if (order.getStatus() == OrderStatus.CONFIRMED) {
            return;
        }
        if (order.getStatus() != OrderStatus.AWAITING_VERIFICATION) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order is not awaiting verification");
        }
        inventoryPayment.confirm(order.getReservationId(), tenant, payment);
        order.confirm();
        event(order, "ORDER_CONFIRMED");
    }

    @Transactional
    public void failFromPayment(UUID id, UUID tenant) {
        OrderEntity order = requireTenant(lockOrder(id), tenant);
        if (order.getStatus() == OrderStatus.CONFIRMED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Confirmed order cannot be rejected");
        }
        failOrder(order);
    }

    @Transactional(readOnly = true)
    public OrderEntity confirmedOrder(UUID id, UUID tenant) {
        OrderEntity order = requireTenant(findOrder(id), tenant);
        if (order.getStatus() != OrderStatus.CONFIRMED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order confirmation requires verified payment");
        }
        return order;
    }

    @Transactional(readOnly = true)
    public List<OrderEntity> own(UUID buyerId) {
        return orders.findByUserId(buyerId);
    }

    @Transactional(readOnly = true)
    public List<OrderEntity> tenant(UUID tenantId) {
        return orders.findByTenantId(tenantId);
    }

    @Transactional(readOnly = true)
    public TenantSummary tenantSummary(UUID tenantId) {
        long confirmedTicketCount = orders.sumQuantityByTenantIdAndStatus(tenantId, OrderStatus.CONFIRMED);
        long paymentProofsAwaitingReview =
                orders.countByTenantIdAndStatus(tenantId, OrderStatus.AWAITING_VERIFICATION);
        return new TenantSummary(confirmedTicketCount, paymentProofsAwaitingReview);
    }

    @Transactional(readOnly = true)
    public List<OrderEntity> expired(Instant before) {
        return orders.findTop100ByStatusInAndCreatedAtBeforeOrderByCreatedAtAsc(
                // Orders under organizer review never time out; they end by approval or rejection.
                List.of(OrderStatus.AWAITING_PAYMENT), before.minusSeconds(900));
    }

    @Transactional(readOnly = true)
    public boolean owns(UUID id, UUID user, UUID tenant) {
        return orders.findById(id).map(o -> o.getUserId().equals(user) && o.getTenantId().equals(tenant)).orElse(false);
    }

    @Transactional(readOnly = true)
    public PaymentDetails paymentDetails(UUID id, UUID tenant) {
        return details(requireTenant(findOrder(id), tenant));
    }

    @Transactional(readOnly = true)
    public PaymentDetails paymentDetailsInternal(UUID id) {
        return details(findOrder(id));
    }

    private PaymentDetails details(OrderEntity order) {
        return new PaymentDetails(order.getId(), order.getTenantId(), order.getUserId(), order.getEventId(),
                order.getQuantity(), order.getStatus().name(), order.getAmount(), order.getCurrency(),
                order.getId().toString());
    }

    private OrderEntity findOrder(UUID id) {
        return orders.findById(id).orElseThrow(OrderApplicationService::orderNotFound);
    }

    private OrderEntity lockOrder(UUID id) {
        return orders.findForUpdate(id).orElseThrow(OrderApplicationService::orderNotFound);
    }

    private static ResponseStatusException orderNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
    }

    private static OrderEntity requireBuyer(OrderEntity order, UUID buyerId) {
        if (!order.getUserId().equals(buyerId)) {
            throw orderNotFound();
        }
        return order;
    }

    private static OrderEntity requireTenant(OrderEntity order, UUID tenant) {
        if (!order.getTenantId().equals(tenant)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tenant mismatch");
        }
        return order;
    }

    private void event(OrderEntity order, String type) {
        outbox.save(new OutboxEventEntity(order.getId(), type,
                "{\"orderId\":\"" + order.getId() + "\",\"status\":\"" + order.getStatus() + "\"}"));
    }

    public record TenantSummary(long confirmedTicketCount, long paymentProofsAwaitingReview) {}
}
