package com.yongdrel.ticket_inventory_service.application.service;

import com.yongdrel.ticket_inventory_service.adapter.out.persistence.*;
import com.yongdrel.ticket_inventory_service.application.port.*;
import com.yongdrel.ticket_inventory_service.application.port.EventOwnershipPort.EventInfo;
import com.yongdrel.ticket_inventory_service.domain.model.ReservationStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketInventoryApplicationServiceTest {
    @Mock InventoryRepository inventories;
    @Mock ReservationRepository reservations;
    @Mock EventOwnershipPort ownership;
    @Mock PaymentVerificationPort payments;
    @Mock PlatformTransactionManager transactionManager;

    private final UUID tenant = UUID.randomUUID();
    private final UUID event = UUID.randomUUID();
    private final UUID buyer = UUID.randomUUID();
    private final LocalDateTime utcNow = LocalDateTime.now(ZoneOffset.UTC);
    private TicketInventoryApplicationService service;

    @BeforeEach
    void setUp() {
        service = new TicketInventoryApplicationService(inventories, reservations, ownership, payments, transactionManager, 900);
    }

    @Test
    void reservesActiveEventForBuyerUsingTrustedTenant() {
        eventInfo("ACTIVE", utcNow.minusHours(1), utcNow.plusHours(1));
        InventoryEntity inventory = lockedInventory(tenant);
        when(reservations.saveAndFlush(any(ReservationEntity.class))).thenAnswer(call -> call.getArgument(0));

        ReservationEntity reservation = service.reserve(event, buyer, 2, "key");

        assertEquals(tenant, reservation.getTenantId());
        assertEquals(buyer, reservation.getUserId());
        assertEquals(2, inventory.getReserved());
        assertEquals(new BigDecimal("12.35"), reservation.getUnitPrice());
        assertEquals(new BigDecimal("24.70"), reservation.getAmount());
        assertEquals("BTN", reservation.getCurrency());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "SCHEDULED", "COMPLETED", "CANCELLED"})
    void rejectsEventOutsideActiveStatus(String status) {
        eventInfo(status, utcNow.minusHours(1), utcNow.plusHours(1));
        assertNoHold(HttpStatus.CONFLICT, lockedInventory(tenant));
    }

    @Test
    void rejectsEventsBeforeStartAndAtOrAfterEnd() {
        InventoryEntity inventory = lockedInventory(tenant);
        eventInfo("ACTIVE", utcNow.plusHours(1), utcNow.plusHours(2));
        assertNoHold(HttpStatus.CONFLICT, inventory);
        eventInfo("ACTIVE", utcNow.minusHours(1), utcNow);
        assertNoHold(HttpStatus.CONFLICT, inventory);
    }

    @Test
    void rejectsUnavailableOrIncompleteTrustedEventData() {
        when(ownership.find(event)).thenReturn(Optional.empty());
        assertStatus(HttpStatus.SERVICE_UNAVAILABLE, () -> service.reserve(event, buyer, 1, "key"));
        verifyNoInteractions(inventories, reservations);

        eventInfo("ACTIVE", null, utcNow.plusHours(1));
        assertNoHold(HttpStatus.SERVICE_UNAVAILABLE, lockedInventory(tenant));
    }

    @Test
    void rejectsMissingOrInvalidPricingWithoutHoldingCapacity() {
        InventoryEntity inventory = lockedInventory(tenant);
        for (EventInfo invalid : List.of(pricedEvent(null, "BTN"), pricedEvent(BigDecimal.ONE, null),
                pricedEvent(BigDecimal.ZERO, "BTN"), pricedEvent(BigDecimal.valueOf(-1), "BTN"),
                pricedEvent(new BigDecimal("1.001"), "BTN"), pricedEvent(BigDecimal.ONE, "ZZZ"),
                pricedEvent(new BigDecimal("1.01"), "JPY"), pricedEvent(new BigDecimal("1.001"), "KWD"))) {
            when(ownership.find(event)).thenReturn(Optional.of(invalid));
            assertNoHold(HttpStatus.SERVICE_UNAVAILABLE, inventory);
        }
    }

    @Test
    void rejectsTotalOutsideDatabasePrecision() {
        when(ownership.find(event)).thenReturn(Optional.of(pricedEvent(new BigDecimal("9999999999999.99"), "BTN")));
        InventoryEntity inventory = lockedInventory(tenant);
        assertStatus(HttpStatus.SERVICE_UNAVAILABLE, () -> service.reserve(event, buyer, 2, "key"));
        assertEquals(0, inventory.getReserved());
        verify(reservations, never()).saveAndFlush(any());
    }

    @Test
    void rejectsInventoryOwnedByDifferentTenant() {
        eventInfo("ACTIVE", utcNow.minusHours(1), utcNow.plusHours(1));
        assertNoHold(HttpStatus.FORBIDDEN, lockedInventory(UUID.randomUUID()));
    }

    @Test
    void replaysMatchingReservationAfterEventCloses() {
        eventInfo("COMPLETED", utcNow.minusHours(2), utcNow.minusHours(1));
        ReservationEntity prior = reservation(event, buyer);
        when(reservations.findByTenantIdAndIdempotencyKey(tenant, "key")).thenReturn(Optional.of(prior));

        ReservationEntity replay = service.reserve(event, buyer, 1, "key");
        assertSame(prior, replay);
        assertNull(replay.getUnitPrice());
        assertNull(replay.getAmount());
        assertNull(replay.getCurrency());
        verifyNoInteractions(inventories);
    }

    @Test
    void rechecksReplayAfterAcquiringInventoryLock() {
        eventInfo("ACTIVE", utcNow.minusHours(1), utcNow.plusHours(1));
        InventoryEntity inventory = lockedInventory(tenant);
        ReservationEntity prior = reservation(event, buyer);
        when(reservations.findByTenantIdAndIdempotencyKey(tenant, "key"))
                .thenReturn(Optional.empty(), Optional.of(prior));

        assertSame(prior, service.reserve(event, buyer, 1, "key"));
        assertEquals(0, inventory.getReserved());
        verify(reservations, never()).saveAndFlush(any());
    }

    @Test
    void rejectsReplayForDifferentBuyerEventOrQuantity() {
        eventInfo("ACTIVE", utcNow.minusHours(1), utcNow.plusHours(1));
        when(reservations.findByTenantIdAndIdempotencyKey(tenant, "key"))
                .thenReturn(Optional.of(reservation(event, buyer)));
        assertStatus(HttpStatus.CONFLICT, () -> service.reserve(event, UUID.randomUUID(), 1, "key"));
        assertStatus(HttpStatus.CONFLICT, () -> service.reserve(event, buyer, 2, "key"));

        when(reservations.findByTenantIdAndIdempotencyKey(tenant, "key"))
                .thenReturn(Optional.of(reservation(UUID.randomUUID(), buyer)));
        assertStatus(HttpStatus.CONFLICT, () -> service.reserve(event, buyer, 1, "key"));
        verifyNoInteractions(inventories);
    }

    @Test
    void preventsOtherBuyersFromConfirmingOrReleasing() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        ReservationEntity reservation = reservation(event, buyer);
        when(reservations.findForUpdate(reservation.getId())).thenReturn(Optional.of(reservation));
        UUID otherBuyer = UUID.randomUUID();

        assertStatus(HttpStatus.FORBIDDEN,
                () -> service.confirmForBuyer(reservation.getId(), otherBuyer, UUID.randomUUID()));
        assertStatus(HttpStatus.FORBIDDEN, () -> service.releaseForBuyer(reservation.getId(), otherBuyer));
        assertEquals(ReservationStatus.RESERVED, reservation.getStatus());
        verifyNoInteractions(payments, inventories);
    }

    @Test
    void confirmationVerifiesPaymentUsingStoredTenantAndFailsClosed() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        ReservationEntity reservation = reservation(event, buyer);
        UUID id = reservation.getId();
        UUID payment = UUID.randomUUID();
        when(reservations.findForUpdate(id)).thenReturn(Optional.of(reservation));

        assertStatus(HttpStatus.SERVICE_UNAVAILABLE, () -> service.confirmForBuyer(id, buyer, payment));
        verify(payments).verify(payment, id, tenant);
        assertEquals(ReservationStatus.RESERVED, reservation.getStatus());
    }

    @Test
    void deadlineIsInclusive() {
        Instant deadline = Instant.parse("2030-01-01T00:00:00Z");
        assertFalse(TicketInventoryApplicationService.deadlineReached(deadline, deadline.minusNanos(1)));
        assertTrue(TicketInventoryApplicationService.deadlineReached(deadline, deadline));
        assertTrue(TicketInventoryApplicationService.deadlineReached(deadline, deadline.plusNanos(1)));
    }

    @Test
    void repeatedReleaseTakesInventoryLockOnlyOnce() {
        ReservationEntity reservation = reservation(event, buyer);
        InventoryEntity inventory = lockedInventory(tenant);
        inventory.reserve(1);
        when(reservations.findForUpdate(reservation.getId())).thenReturn(Optional.of(reservation));

        service.releaseForBuyer(reservation.getId(), buyer);
        service.releaseForBuyer(reservation.getId(), buyer);

        assertEquals(ReservationStatus.RELEASED, reservation.getStatus());
        assertEquals(0, inventory.getReserved());
        verify(inventories, times(1)).findForUpdate(event);
    }

    @Test
    void reviewHoldIsSetOnLiveReservations() {
        ReservationEntity reservation = reservation(event, buyer);
        when(reservations.findForUpdate(reservation.getId())).thenReturn(Optional.of(reservation));

        service.holdForReview(reservation.getId(), tenant);

        assertTrue(reservation.isReviewHold());
        assertEquals(ReservationStatus.RESERVED, reservation.getStatus());
    }

    @Test
    void reviewHoldIsRefusedOnceTheReservationHasExpired() {
        ReservationEntity reservation = expiredReservation();
        InventoryEntity inventory = lockedInventory(tenant);
        inventory.reserve(1);
        when(reservations.findForUpdate(reservation.getId())).thenReturn(Optional.of(reservation));

        assertStatus(HttpStatus.GONE, () -> service.holdForReview(reservation.getId(), tenant));
        assertEquals(ReservationStatus.EXPIRED, reservation.getStatus());
        assertEquals(0, inventory.getReserved());
    }

    @Test
    void heldReservationsSurviveTheirDeadlineAndCanStillBeApproved() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        ReservationEntity reservation = expiredReservation();
        reservation.holdForReview();
        UUID payment = UUID.randomUUID();
        when(reservations.findForUpdate(reservation.getId())).thenReturn(Optional.of(reservation));

        service.confirmInternal(reservation.getId(), tenant, payment);

        assertEquals(ReservationStatus.CONFIRMED, reservation.getStatus());
        assertEquals(payment, reservation.getPaymentId());
        verifyNoInteractions(inventories);
    }

    @Test
    void heldReservationsPastTheirDeadlineCanStillBeRejected() {
        ReservationEntity reservation = expiredReservation();
        reservation.holdForReview();
        InventoryEntity inventory = lockedInventory(tenant);
        inventory.reserve(1);
        when(reservations.findForUpdate(reservation.getId())).thenReturn(Optional.of(reservation));

        service.release(reservation.getId(), tenant);

        assertEquals(ReservationStatus.RELEASED, reservation.getStatus());
        assertEquals(0, inventory.getReserved());
    }

    private ReservationEntity expiredReservation() {
        return new ReservationEntity(tenant, event, buyer, 1, "key", Instant.now().minusSeconds(1));
    }

    private void eventInfo(String status, LocalDateTime start, LocalDateTime end) {
        when(ownership.find(event)).thenReturn(Optional.of(new EventInfo(event, status, end, tenant, start, new BigDecimal("12.35"), "BTN")));
    }

    private EventInfo pricedEvent(BigDecimal price, String currency) {
        return new EventInfo(event, "ACTIVE", utcNow.plusHours(1), tenant, utcNow.minusHours(1), price, currency);
    }

    private InventoryEntity lockedInventory(UUID inventoryTenant) {
        InventoryEntity inventory = new InventoryEntity(event, inventoryTenant, 10);
        when(inventories.findForUpdate(event)).thenReturn(Optional.of(inventory));
        return inventory;
    }

    private ReservationEntity reservation(UUID eventId, UUID user) {
        return new ReservationEntity(tenant, eventId, user, 1, "key", Instant.now().plusSeconds(100));
    }

    private void assertNoHold(HttpStatus status, InventoryEntity inventory) {
        assertStatus(status, () -> service.reserve(event, buyer, 1, "key"));
        assertEquals(0, inventory.getReserved());
        verify(reservations, never()).saveAndFlush(any());
    }

    private static void assertStatus(HttpStatus status, Runnable call) {
        assertEquals(status, assertThrows(ResponseStatusException.class, call::run).getStatusCode());
    }
}
