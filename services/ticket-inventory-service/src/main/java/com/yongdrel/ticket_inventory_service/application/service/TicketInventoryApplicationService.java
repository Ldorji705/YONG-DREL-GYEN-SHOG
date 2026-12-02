package com.yongdrel.ticket_inventory_service.application.service;

import com.yongdrel.ticket_inventory_service.adapter.out.persistence.*;
import com.yongdrel.ticket_inventory_service.application.port.*;
import com.yongdrel.ticket_inventory_service.domain.model.ReservationStatus;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;

import com.yongdrel.ticket_inventory_service.application.port.EventOwnershipPort.EventInfo;

@Service
public class TicketInventoryApplicationService {
    private static final Logger log = LoggerFactory.getLogger(TicketInventoryApplicationService.class);
    private static final int EXPIRY_BATCH_SIZE = 100;
    private static final int PRICE_SCALE = 2;
    private static final int PRICE_PRECISION = 15;
    private final TransactionTemplate transitionTransaction;
    private final InventoryRepository inventories; private final ReservationRepository reservations;
    private final EventOwnershipPort ownership; private final PaymentVerificationPort payments; private final long ttlSeconds;
    public TicketInventoryApplicationService(InventoryRepository inventories, ReservationRepository reservations,
            EventOwnershipPort ownership, PaymentVerificationPort payments,
            PlatformTransactionManager transactionManager,
            @Value("${app.reservation.ttl-seconds:900}") long ttlSeconds) {
        transitionTransaction = new TransactionTemplate(transactionManager);
        transitionTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.inventories=inventories; this.reservations=reservations; this.ownership=ownership; this.payments=payments; this.ttlSeconds=ttlSeconds;
    }
    @Transactional(readOnly = true)
    public Availability availability(UUID eventId) {
        UUID tenantId = requireEvent(eventId).tenantId();
        InventoryEntity inventory = inventories.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventory not configured"));
        requireInventoryTenant(inventory, tenantId);
        return new Availability(inventory.getCapacity(), inventory.getReserved(),
                inventory.getCapacity() - inventory.getReserved());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReservationEntity reserve(UUID eventId, UUID userId, int quantity, String key) {
        if (quantity < 1 || key == null || key.isBlank() || key.length() > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid reservation");
        }
        EventInfo event = requireEvent(eventId);
        UUID tenantId = event.tenantId();
        Optional<ReservationEntity> prior = reservations.findByTenantIdAndIdempotencyKey(tenantId, key);
        if (prior.isPresent()) {
            return replay(prior.get(), eventId, userId, quantity);
        }
        InventoryEntity inventory = inventories.findForUpdate(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventory not configured"));
        requireInventoryTenant(inventory, tenantId);

        // Another request for this event may have committed while we waited for the lock.
        prior = reservations.findByTenantIdAndIdempotencyKey(tenantId, key);
        if (prior.isPresent()) {
            return replay(prior.get(), eventId, userId, quantity);
        }

        if (event.status() == null || event.startDate() == null || event.endDate() == null) {
            throw eventUnavailable();
        }
        Instant now = Instant.now();
        LocalDateTime utcNow = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        if (!"ACTIVE".equals(event.status()) || utcNow.isBefore(event.startDate())
                || !utcNow.isBefore(event.endDate())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Event is not open for sales");
        }
        if (inventory.getCapacity() - inventory.getReserved() < quantity) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient ticket availability");
        }
        ReservationPrice price = priceFor(event, quantity);
        inventory.reserve(quantity);
        try {
            return reservations.saveAndFlush(new ReservationEntity(
                    tenantId, eventId, userId, quantity, key, now.plusSeconds(ttlSeconds),
                    price.unitPrice(), price.amount(), price.currency()));
        } catch (DataIntegrityViolationException ex) {
            // A request for a different event can race on the same tenant and key.
            if (ex.getCause() instanceof ConstraintViolationException violation
                    && violation.getConstraintName() != null
                    && (violation.getConstraintName().equals("uk_reservation_idempotency")
                    || violation.getConstraintName().endsWith(".uk_reservation_idempotency"))) {
                throw idempotencyConflict();
            }
            throw ex;
        }
    }

    private static ReservationPrice priceFor(EventInfo event, int quantity) {
        if (event.ticketPrice() == null || event.ticketPrice().signum() <= 0 || event.currency() == null) {
            throw invalidPrice();
        }
        try {
            int currencyScale = Currency.getInstance(event.currency()).getDefaultFractionDigits();
            if (currencyScale < 0) {
                throw invalidPrice();
            }
            BigDecimal unitPrice = event.ticketPrice().setScale(currencyScale, RoundingMode.UNNECESSARY)
                    .setScale(PRICE_SCALE, RoundingMode.UNNECESSARY);
            BigDecimal amount = unitPrice.multiply(BigDecimal.valueOf(quantity));
            if (unitPrice.precision() > PRICE_PRECISION || amount.precision() > PRICE_PRECISION) {
                throw invalidPrice();
            }
            return new ReservationPrice(unitPrice, amount, event.currency());
        } catch (IllegalArgumentException | ArithmeticException ex) {
            throw invalidPrice();
        }
    }

    private static ResponseStatusException invalidPrice() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Trusted event pricing unavailable");
    }

    private record ReservationPrice(BigDecimal unitPrice, BigDecimal amount, String currency) {}

    public ReservationEntity confirmForBuyer(UUID id, UUID buyerId, UUID paymentId) {
        ReservationEntity confirmed = transitionTransaction.execute(transaction -> {
            ReservationEntity reservation = lockReservation(id);
            requireBuyer(reservation, buyerId);
            return confirm(reservation, paymentId, true);
        });
        return requireConfirmed(confirmed);
    }

    public void confirmInternal(UUID id, UUID tenantId, UUID paymentId) {
        ReservationEntity confirmed = transitionTransaction.execute(transaction -> {
            ReservationEntity reservation = lockReservation(id);
            requireTenant(reservation, tenantId);
            return confirm(reservation, paymentId, false);
        });
        requireConfirmed(confirmed);
    }

    // A null result reports a terminal hold after the transaction has committed.
    private ReservationEntity confirm(ReservationEntity reservation, UUID paymentId, boolean verifyPayment) {
        if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
            if (!paymentId.equals(reservation.getPaymentId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Reservation belongs to a different payment");
            }
            return reservation;
        }
        if (reservation.getStatus() != ReservationStatus.RESERVED || expireIfDue(reservation)) {
            return null;
        }
        if (verifyPayment) {
            if (!payments.verify(paymentId, reservation.getId(), reservation.getTenantId())) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Payment verification unavailable or untrusted");
            }
            if (expireIfDue(reservation)) {
                return null;
            }
        }
        reservation.confirm(paymentId);
        return reservation;
    }

    private static ReservationEntity requireConfirmed(ReservationEntity confirmed) {
        if (confirmed == null) {
            throw new ResponseStatusException(HttpStatus.GONE, "Reservation expired");
        }
        return confirmed;
    }

    @Transactional
    public void release(UUID id, UUID tenantId) {
        ReservationEntity reservation = lockReservation(id);
        requireTenant(reservation, tenantId);
        releaseIfReserved(reservation);
    }

    /** Keeps the tickets held while the organizer reviews submitted payment proof. Idempotent. */
    @Transactional
    public void holdForReview(UUID id, UUID tenantId) {
        ReservationEntity reservation = lockReservation(id);
        requireTenant(reservation, tenantId);
        if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
            return;
        }
        if (reservation.getStatus() != ReservationStatus.RESERVED || expireIfDue(reservation)) {
            throw new ResponseStatusException(HttpStatus.GONE, "Reservation expired");
        }
        reservation.holdForReview();
    }

    @Transactional
    public void releaseForBuyer(UUID id, UUID buyerId) {
        ReservationEntity reservation = lockReservation(id);
        requireBuyer(reservation, buyerId);
        releaseIfReserved(reservation);
    }

    private void releaseIfReserved(ReservationEntity reservation) {
        if (reservation.getStatus() == ReservationStatus.RESERVED && !expireIfDue(reservation)) {
            returnCapacity(reservation);
            reservation.release();
        }
    }

    @Transactional(readOnly = true)
    public ReservationEntity internalReservation(UUID id, UUID tenant, UUID user) {
        ReservationEntity reservation = reservations.findById(id).orElseThrow(
                TicketInventoryApplicationService::reservationNotFound);
        requireTenant(reservation, tenant);
        requireBuyer(reservation, user);
        return reservation;
    }

    @Transactional(readOnly = true)
    public ReservationEntity internalReservationForBuyer(UUID id, UUID buyerId) {
        ReservationEntity reservation = reservations.findById(id).orElseThrow(
                TicketInventoryApplicationService::reservationNotFound);
        requireBuyer(reservation, buyerId);
        return reservation;
    }

    @Scheduled(fixedDelayString = "${app.reservation.expiry-scan-ms:30000}")
    public void expire() {
        List<UUID> candidates = reservations.findExpiryCandidates(
                ReservationStatus.RESERVED, Instant.now(), PageRequest.of(0, EXPIRY_BATCH_SIZE));
        for (UUID id : candidates) {
            try {
                transitionTransaction.executeWithoutResult(transaction ->
                        reservations.findForUpdate(id)
                                .filter(reservation -> reservation.getStatus() == ReservationStatus.RESERVED)
                                .ifPresent(this::expireIfDue));
            } catch (RuntimeException ex) {
                log.error("Could not expire reservation {}", id, ex);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<ReservationEntity> expired(Instant before) {
        return reservations.findTop100ByStatusAndReviewHoldFalseAndExpiresAtLessThanEqualOrderByExpiresAtAsc(
                ReservationStatus.RESERVED, before);
    }

    private boolean expireIfDue(ReservationEntity reservation) {
        if (reservation.isReviewHold() || !deadlineReached(reservation.getExpiresAt(), Instant.now())) {
            return false;
        }
        returnCapacity(reservation);
        reservation.expire();
        return true;
    }

    static boolean deadlineReached(Instant expiresAt, Instant now) {
        return !expiresAt.isAfter(now);
    }

    private void returnCapacity(ReservationEntity reservation) {
        InventoryEntity inventory = inventories.findForUpdate(reservation.getEventId())
                .orElseThrow(() -> new IllegalStateException("Reservation inventory is missing"));
        if (!reservation.getTenantId().equals(inventory.getTenantId())
                || reservation.getQuantity() < 1 || inventory.getReserved() < reservation.getQuantity()) {
            throw new IllegalStateException("Reservation inventory is inconsistent");
        }
        inventory.release(reservation.getQuantity());
    }

    private ReservationEntity lockReservation(UUID id) {
        return reservations.findForUpdate(id).orElseThrow(TicketInventoryApplicationService::reservationNotFound);
    }

    private static ResponseStatusException reservationNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation not found");
    }

    private static void requireTenant(ReservationEntity reservation, UUID tenantId) {
        if (!reservation.getTenantId().equals(tenantId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tenant mismatch");
        }
    }

    private static void requireBuyer(ReservationEntity reservation, UUID buyerId) {
        if (!reservation.getUserId().equals(buyerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Reservation belongs to another buyer");
        }
    }

    private EventInfo requireEvent(UUID eventId) {
        return ownership.find(eventId)
                .filter(event -> eventId.equals(event.id()) && event.tenantId() != null)
                .orElseThrow(TicketInventoryApplicationService::eventUnavailable);
    }

    private static ResponseStatusException eventUnavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Trusted event data unavailable");
    }

    private static void requireInventoryTenant(InventoryEntity inventory, UUID tenantId) {
        if (!tenantId.equals(inventory.getTenantId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Event inventory tenant mismatch");
        }
    }

    private static ReservationEntity replay(ReservationEntity prior, UUID eventId, UUID buyerId, int quantity) {
        if (!prior.getUserId().equals(buyerId) || !prior.getEventId().equals(eventId)
                || prior.getQuantity() != quantity) {
            throw idempotencyConflict();
        }
        return prior;
    }

    private static ResponseStatusException idempotencyConflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key already used");
    }

    public record Availability(int capacity,int reserved,int available) {}
}
