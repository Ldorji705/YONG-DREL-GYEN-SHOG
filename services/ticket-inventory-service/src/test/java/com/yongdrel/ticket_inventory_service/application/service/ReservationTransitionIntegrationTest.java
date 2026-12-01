package com.yongdrel.ticket_inventory_service.application.service;

import com.yongdrel.ticket_inventory_service.adapter.in.web.InternalInventoryController;
import com.yongdrel.ticket_inventory_service.adapter.out.persistence.InventoryEntity;
import com.yongdrel.ticket_inventory_service.adapter.out.persistence.InventoryRepository;
import com.yongdrel.ticket_inventory_service.adapter.out.persistence.ReservationEntity;
import com.yongdrel.ticket_inventory_service.adapter.out.persistence.ReservationRepository;
import com.yongdrel.ticket_inventory_service.application.port.EventOwnershipPort;
import com.yongdrel.ticket_inventory_service.application.port.EventOwnershipPort.EventInfo;
import com.yongdrel.ticket_inventory_service.application.port.PaymentVerificationPort;
import com.yongdrel.ticket_inventory_service.domain.model.ReservationStatus;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.mysql.MySQLContainer;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@EnabledIfEnvironmentVariable(named = "RUN_INVENTORY_MYSQL_TESTS", matches = "true")
@SpringBootTest(properties = {
        "app.services.event-url=http://127.0.0.1:1",
        "app.services.payment-url=http://127.0.0.1:1",
        "app.internal.event-api-key=isolated-test",
        "app.internal.payment-api-key=isolated-test",
        "app.internal.api-key=isolated-test",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.rabbitmq.host=127.0.0.1",
        "spring.rabbitmq.port=1",
        "app.reservation.expiry-scan-ms=3600000"
})
class ReservationTransitionIntegrationTest {
    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
            .withTmpFs(Map.of("/var/lib/mysql", "rw"));
    private static Path publicKeyFile;
    private final UUID tenant = UUID.randomUUID();
    private final UUID buyer = UUID.randomUUID();
    private final UUID payment = UUID.randomUUID();

    @Autowired TicketInventoryApplicationService service;
    @Autowired InventoryRepository inventories;
    @Autowired ReservationRepository reservations;
    @MockitoBean PaymentVerificationPort payments;
    @MockitoBean EventOwnershipPort events;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws IOException, GeneralSecurityException {
        publicKeyFile = Files.createTempFile("inventory-test-public", ".pem");
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var key = Base64.getMimeEncoder(64, new byte[]{'\n'})
                .encodeToString(generator.generateKeyPair().getPublic().getEncoded());
        Files.writeString(publicKeyFile, "-----BEGIN PUBLIC KEY-----\n" + key + "\n-----END PUBLIC KEY-----\n");
        MYSQL.start();
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.security.oauth2.resourceserver.jwt.public-key-location", () -> publicKeyFile.toUri().toString());
    }

    @AfterAll
    static void stopContainer() throws IOException {
        try {
            MYSQL.stop();
        } finally {
            if (publicKeyFile != null) {
                Files.deleteIfExists(publicKeyFile);
            }
        }
    }

    @Test
    void buyerConfirmationReturnsGoneAfterCommittingExpiry() {
        ReservationEntity reservation = holdUntil(Instant.now().minusSeconds(10));

        assertEquals(HttpStatus.GONE, status(() -> service.confirmForBuyer(reservation.getId(), buyer, payment)));
        assertState(reservation, ReservationStatus.EXPIRED, 0);
        verifyNoInteractions(payments);
    }

    @Test
    void internalConfirmationReturnsGoneAfterCommittingExpiry() throws Exception {
        ReservationEntity reservation = holdUntil(Instant.now().minusSeconds(10));

        MockMvcBuilders.standaloneSetup(new InternalInventoryController(service, "isolated-test"))
                .build()
                .perform(post("/internal/ticket-inventory/reservations/{id}/confirm", reservation.getId())
                        .header("X-Internal-API-Key", "isolated-test")
                        .header("X-Tenant-Id", tenant)
                        .header("X-Payment-Id", payment))
                .andExpect(MockMvcResultMatchers.status().isGone());
        assertState(reservation, ReservationStatus.EXPIRED, 0);
    }

    @Test
    void confirmedReservationOnlyReplaysTheSamePayment() {
        ReservationEntity reservation = holdUntil(Instant.now().plusSeconds(60));
        service.confirmInternal(reservation.getId(), tenant, payment);
        service.confirmInternal(reservation.getId(), tenant, payment);
        assertEquals(HttpStatus.CONFLICT,
                status(() -> service.confirmInternal(reservation.getId(), tenant, UUID.randomUUID())));
        assertState(reservation, ReservationStatus.CONFIRMED, 1);
    }

    @Test
    void concurrentReleaseAndExpiryReturnCapacityOnce() throws Exception {
        ReservationEntity reservation = holdUntil(Instant.now().minusSeconds(10));

        race(() -> status(() -> service.releaseForBuyer(reservation.getId(), buyer)), () -> status(service::expire));
        service.release(reservation.getId(), tenant);
        assertState(reservation, ReservationStatus.EXPIRED, 0);
    }

    @Test
    void concurrentConfirmationAndExpiryCannotConfirmExpiredReservation() throws Exception {
        ReservationEntity reservation = holdUntil(Instant.now().minusSeconds(10));

        List<HttpStatus> results = race(
                () -> status(() -> service.confirmForBuyer(reservation.getId(), buyer, payment)),
                () -> status(service::expire));

        assertEquals(HttpStatus.GONE, results.get(0));
        assertState(reservation, ReservationStatus.EXPIRED, 0);
        verifyNoInteractions(payments);
    }

    @Test
    void concurrentConfirmationAndReleaseHaveOneTerminalResult() throws Exception {
        ReservationEntity reservation = holdUntil(Instant.now().plusSeconds(60));
        when(payments.verify(payment, reservation.getId(), tenant)).thenReturn(true);

        List<HttpStatus> results = race(
                () -> status(() -> service.confirmForBuyer(reservation.getId(), buyer, payment)),
                () -> status(() -> service.releaseForBuyer(reservation.getId(), buyer)));

        if (results.get(0) == HttpStatus.OK) {
            assertState(reservation, ReservationStatus.CONFIRMED, 1);
        } else {
            assertEquals(HttpStatus.GONE, results.get(0));
            assertState(reservation, ReservationStatus.RELEASED, 0);
        }
    }

    @Test
    void failedPaymentVerificationLeavesHoldUntouched() {
        ReservationEntity reservation = holdUntil(Instant.now().plusSeconds(60));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,
                status(() -> service.confirmForBuyer(reservation.getId(), buyer, payment)));
        assertState(reservation, ReservationStatus.RESERVED, 1);
    }

    @Test
    void successfulVerificationCannotConfirmAfterDeadline() {
        Instant deadline = Instant.now().plusSeconds(2);
        ReservationEntity reservation = holdUntil(deadline);
        when(payments.verify(payment, reservation.getId(), tenant)).thenAnswer(call -> {
            while (Instant.now().isBefore(deadline)) {
                Thread.sleep(20);
            }
            return true;
        });

        assertEquals(HttpStatus.GONE, status(() -> service.confirmForBuyer(reservation.getId(), buyer, payment)));
        verify(payments).verify(payment, reservation.getId(), tenant);
        assertState(reservation, ReservationStatus.EXPIRED, 0);
    }

    @Test
    void concurrentMatchingReservationsPersistOnePriceSnapshotAndReplayItAfterPriceChanges() throws Exception {
        UUID eventId = UUID.randomUUID();
        inventories.saveAndFlush(new InventoryEntity(eventId, tenant, 3));
        eventPrice(eventId, "4.25", "BTN");

        List<HttpStatus> results = race(
                () -> status(() -> service.reserve(eventId, buyer, 3, "checkout")),
                () -> status(() -> service.reserve(eventId, buyer, 3, "checkout")));

        assertEquals(List.of(HttpStatus.OK, HttpStatus.OK), results);
        ReservationEntity stored = reservations.findByTenantIdAndIdempotencyKey(tenant, "checkout").orElseThrow();
        assertEquals(new BigDecimal("4.25"), stored.getUnitPrice());
        assertEquals(new BigDecimal("12.75"), stored.getAmount());
        assertEquals("BTN", stored.getCurrency());

        eventPrice(eventId, "9.50", "USD");
        ReservationEntity replay = service.reserve(eventId, buyer, 3, "checkout");
        assertEquals(stored.getId(), replay.getId());
        assertEquals(stored.getUnitPrice(), replay.getUnitPrice());
        assertEquals(stored.getAmount(), replay.getAmount());
        assertEquals(stored.getCurrency(), replay.getCurrency());
        assertEquals(3, inventories.findById(eventId).orElseThrow().getReserved());
        assertEquals(HttpStatus.CONFLICT, status(() -> service.reserve(eventId, buyer, 1, "new-hold")));
    }

    @Test
    void protectedBuyerLookupReturnsOnlyOwnerDataAndDoesNotRepriceLegacyReservations() throws Exception {
        ReservationEntity legacy = holdUntil(Instant.now().plusSeconds(60));
        var mvc = MockMvcBuilders.standaloneSetup(new InternalInventoryController(service, "isolated-test")).build();
        String path = "/internal/ticket-inventory/reservations/{id}/buyer-lookup";
        mvc.perform(get(path, legacy.getId()).header("X-User-Id", buyer))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized());
        mvc.perform(get(path, legacy.getId()).header("X-Internal-API-Key", "isolated-test")
                        .header("X-User-Id", UUID.randomUUID()))
                .andExpect(MockMvcResultMatchers.status().isForbidden());

        var response = mvc.perform(get(path, legacy.getId()).header("X-Internal-API-Key", "isolated-test")
                        .header("X-User-Id", buyer))
                .andExpect(MockMvcResultMatchers.status().isOk()).andReturn().getResponse();
        var body = new tools.jackson.databind.ObjectMapper().readTree(response.getContentAsString());
        assertEquals(9, body.size());
        assertEquals(legacy.getId().toString(), body.get("reservationId").asText());
        assertEquals(legacy.getEventId().toString(), body.get("eventId").asText());
        assertEquals(tenant.toString(), body.get("tenantId").asText());
        assertEquals(buyer.toString(), body.get("buyerId").asText());
        assertEquals(1, body.get("quantity").asInt());
        assertEquals("RESERVED", body.get("status").asText());
        assertTrue(body.hasNonNull("expiresAt"));
        assertTrue(body.get("amount").isNull());
        assertTrue(body.get("currency").isNull());
        assertNull(reservations.findById(legacy.getId()).orElseThrow().getUnitPrice());
        verifyNoInteractions(events);
    }

    private void eventPrice(UUID eventId, String price, String currency) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        when(events.find(eventId)).thenReturn(Optional.of(new EventInfo(eventId, "ACTIVE", now.plusHours(1),
                tenant, now.minusHours(1), new BigDecimal(price), currency)));
    }

    private ReservationEntity holdUntil(Instant deadline) {
        UUID event = UUID.randomUUID();
        InventoryEntity inventory = new InventoryEntity(event, tenant, 1);
        inventory.reserve(1);
        inventories.saveAndFlush(inventory);
        return reservations.saveAndFlush(new ReservationEntity(tenant, event, buyer, 1,
                UUID.randomUUID().toString(), deadline));
    }

    private void assertState(ReservationEntity reservation, ReservationStatus expected, int expectedReserved) {
        ReservationEntity persisted = reservations.findById(reservation.getId()).orElseThrow();
        assertEquals(expected, persisted.getStatus());
        assertEquals(expected == ReservationStatus.CONFIRMED ? payment : null, persisted.getPaymentId());
        InventoryEntity inventory = inventories.findById(reservation.getEventId()).orElseThrow();
        assertEquals(expectedReserved, inventory.getReserved());
        assertTrue(inventory.getReserved() >= 0 && inventory.getReserved() <= inventory.getCapacity());
    }

    private static HttpStatus status(Runnable operation) {
        try {
            operation.run();
            return HttpStatus.OK;
        } catch (ResponseStatusException ex) {
            return HttpStatus.valueOf(ex.getStatusCode().value());
        }
    }

    private static List<HttpStatus> race(Callable<HttpStatus> first, Callable<HttpStatus> second) throws Exception {
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CyclicBarrier start = new CyclicBarrier(2);
        try {
            Future<HttpStatus> a = workers.submit(() -> { start.await(); return first.call(); });
            Future<HttpStatus> b = workers.submit(() -> { start.await(); return second.call(); });
            return List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
        } finally {
            workers.shutdownNow();
        }
    }
}
