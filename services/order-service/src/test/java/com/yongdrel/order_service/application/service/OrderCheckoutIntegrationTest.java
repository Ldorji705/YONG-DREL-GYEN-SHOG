package com.yongdrel.order_service.application.service;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.yongdrel.order_service.adapter.out.payment.PaymentReviewIntentClient;
import com.yongdrel.order_service.adapter.out.persistence.OrderEntity;
import com.yongdrel.order_service.adapter.out.persistence.OrderRepository;
import com.yongdrel.order_service.adapter.out.persistence.OutboxRepository;
import com.yongdrel.order_service.adapter.out.tenant.TenantOwnershipClient;
import com.yongdrel.order_service.application.port.EventCatalogPort;
import com.yongdrel.order_service.application.port.EventCatalogPort.EventDetails;
import com.yongdrel.order_service.application.port.InventoryPaymentPort;
import com.yongdrel.order_service.application.port.TicketInventoryPort;
import com.yongdrel.order_service.domain.model.OrderStatus;
import com.yongdrel.order_service.application.port.TicketInventoryPort.Reservation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.mysql.MySQLContainer;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "RUN_ORDER_MYSQL_TESTS", matches = "true")
@SpringBootTest(properties = {
        "app.services.inventory-url=http://127.0.0.1:1",
        "app.services.payment-url=http://127.0.0.1:1",
        "app.services.payment-proof-url=http://127.0.0.1:1",
        "app.internal.inventory-api-key=isolated-test",
        "app.internal.payment-api-key=isolated-test",
        "app.internal.scheduler-api-key=isolated-read",
        "ORDER_INTERNAL_API_KEY=isolated-payment-order-client"
})
class OrderCheckoutIntegrationTest {
    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
            .withTmpFs(Map.of("/var/lib/mysql", "rw"));
    private static Path keyFile;
    private static KeyPair keyPair;

    private final UUID reservation = UUID.randomUUID();
    private final UUID buyer = UUID.randomUUID();
    private final UUID tenant = UUID.randomUUID();
    private final UUID event = UUID.randomUUID();

    @Autowired OrderApplicationService service;
    @Autowired OrderRepository orders;
    @Autowired OutboxRepository outbox;
    @Autowired WebApplicationContext context;
    @Autowired FilterChainProxy security;
    @MockitoBean TicketInventoryPort inventory;
    @MockitoBean EventCatalogPort eventCatalog;
    @MockitoBean TenantOwnershipClient tenantOwnership;
    @MockitoBean PaymentReviewIntentClient paymentReviews;
    @MockitoBean InventoryPaymentPort inventoryPayment;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keyPair = generator.generateKeyPair();
        keyFile = Files.createTempFile("order-test-public", ".pem");
        var key = Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(keyPair.getPublic().getEncoded());
        Files.writeString(keyFile, "-----BEGIN PUBLIC KEY-----\n" + key + "\n-----END PUBLIC KEY-----\n");
        MYSQL.start();
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.security.oauth2.resourceserver.jwt.public-key-location", () -> keyFile.toUri().toString());
    }

    @AfterAll
    static void stopContainer() throws Exception {
        try {
            MYSQL.stop();
        } finally {
            if (keyFile != null) Files.deleteIfExists(keyFile);
        }
    }

    @Test
    void signedBuyerWithoutTenantCreatesOrderAndPaymentReceivesTrustedPricing() throws Exception {
        Reservation trustedReservation = trustedReservation();
        when(inventory.reservationForBuyer(reservation, buyer)).thenReturn(trustedReservation);
        when(eventCatalog.event(event)).thenReturn(new EventDetails(event, tenant, "Trusted event title"));
        var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        String buyerToken = token(buyer, "USER");
        long before = outbox.count();

        mvc.perform(post("/api/orders").header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":\"" + reservation + "\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.tenantId").value(tenant.toString()))
                .andExpect(jsonPath("$.status").value("AWAITING_PAYMENT"))
                .andExpect(jsonPath("$.quantity").value(2)).andExpect(jsonPath("$.totalAmount").value(25.75))
                .andExpect(jsonPath("$.currency").value("BTN"))
                .andExpect(jsonPath("$.eventTitle").value("Trusted event title"))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty());
        var order = orders.findByReservationId(reservation).orElseThrow();
        assertEquals(event, order.getEventId());
        assertEquals(2, order.getQuantity());
        assertEquals(new BigDecimal("25.75"), order.getAmount());
        assertEquals("Trusted event title", order.getEventTitle());
        assertEquals(trustedReservation.expiresAt(), order.getExpiresAt());
        assertEquals(before + 1, outbox.count());

        mvc.perform(get("/api/orders/me").header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(order.getId().toString()));
        mvc.perform(get("/api/orders/me").param("userId", buyer.toString())
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "USER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));

        mvc.perform(get("/internal/orders/{id}/payment-details", order.getId())
                        .header("X-Internal-API-Key", "isolated-payment-order-client"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(order.getId().toString()))
                .andExpect(jsonPath("$.tenantId").value(tenant.toString()))
                .andExpect(jsonPath("$.userId").value(buyer.toString()))
                .andExpect(jsonPath("$.eventId").value(event.toString()))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.amount").value(25.75))
                .andExpect(jsonPath("$.currency").value("BTN"))
                .andExpect(jsonPath("$.reference").value(order.getId().toString()));
        mvc.perform(post("/internal/orders/{id}/payment-confirmed", order.getId())
                        .header("X-Internal-API-Key", "isolated-read")
                        .header("X-Tenant-Id", tenant).header("X-Payment-Id", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/internal/orders/{id}/payment-confirmed", order.getId())
                        .header("X-Internal-API-Key", "isolated-payment-order-client")
                        .header("X-Tenant-Id", tenant).header("X-Payment-Id", UUID.randomUUID()))
                .andExpect(status().isConflict());
        mvc.perform(get("/internal/orders/{id}/payment-details", order.getId())
                        .header("X-Internal-API-Key", "isolated-read"))
                .andExpect(status().isOk());
        mvc.perform(get("/internal/orders/{id}/ownership", order.getId())
                        .param("userId", buyer.toString()).param("tenantId", tenant.toString())
                        .header("X-Internal-API-Key", "isolated-payment-order-client"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/orders/tenant").param("tenantId", tenant.toString())
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isForbidden());
        verifyNoInteractions(tenantOwnership);

        order.submitProof("proof-reference");
        order.confirm();
        orders.saveAndFlush(order);
        var awaitingReview = new OrderEntity(UUID.randomUUID(), tenant, event, UUID.randomUUID(),
                3, new BigDecimal("12.00"), "BTN");
        awaitingReview.beginPaymentReview(UUID.randomUUID(), UUID.randomUUID());
        orders.saveAndFlush(awaitingReview);

        UUID organizer = UUID.randomUUID();
        String organizerToken = token(organizer, "ORGANIZER");
        mvc.perform(get("/api/orders/tenant").param("tenantId", tenant.toString())
                        .header("Authorization", "Bearer " + organizerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(order.getId().toString()));
        verify(tenantOwnership).requireOwnership(tenant, organizer, organizerToken);
        mvc.perform(get("/api/orders/tenant/summary").param("tenantId", tenant.toString())
                        .header("Authorization", "Bearer " + organizerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmedTicketCount").value(2))
                .andExpect(jsonPath("$.paymentProofsAwaitingReview").value(1));
        mvc.perform(get("/api/orders/tenant/summary").param("tenantId", tenant.toString())
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isForbidden());

        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
                .when(tenantOwnership).requireOwnership(tenant, organizer, organizerToken);
        mvc.perform(get("/api/orders/tenant").param("tenantId", tenant.toString())
                        .header("Authorization", "Bearer " + organizerToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/orders/tenant/summary").param("tenantId", tenant.toString())
                        .header("Authorization", "Bearer " + organizerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void concurrentCreatesShareOneOrderAndOneOutboxEntry() throws Exception {
        when(eventCatalog.event(event)).thenReturn(new EventDetails(event, tenant, "Trusted event title"));
        var bothLookedUp = new CyclicBarrier(2);
        when(inventory.reservationForBuyer(reservation, buyer)).thenAnswer(invocation -> {
            bothLookedUp.await(8, TimeUnit.SECONDS);
            return trustedReservation();
        });
        long before = outbox.count();
        var workers = Executors.newFixedThreadPool(2);
        try {
            var first = workers.submit(() -> service.create(buyer, reservation));
            var second = workers.submit(() -> service.create(buyer, reservation));
            var winner = first.get(12, TimeUnit.SECONDS);
            assertEquals(winner.getId(), second.get(12, TimeUnit.SECONDS).getId());
            assertEquals(winner.getId(), orders.findByReservationId(reservation).orElseThrow().getId());
            assertEquals(before + 1, outbox.count());
            assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                    () -> service.create(UUID.randomUUID(), reservation)).getStatusCode());
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void reviewCallbackAuthenticatesAndPersistsExactBindingOnce() throws Exception {
        var order = orders.saveAndFlush(new OrderEntity(buyer, tenant, event, reservation));
        UUID id = order.getId();
        UUID payment = UUID.randomUUID();
        UUID proof = UUID.randomUUID();
        var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        String route = "/internal/orders/{id}/payment-review";
        String payload = reviewBody(payment, proof, buyer, tenant);
        long before = outbox.count();

        mvc.perform(post(route, id).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isUnauthorized());
        for (String wrong : new String[]{"wrong", "isolated-read", "isolated-test"}) {
            mvc.perform(post(route, id).contentType(MediaType.APPLICATION_JSON).content(payload)
                            .header("X-Internal-API-Key", wrong))
                    .andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(paymentReviews);

        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(route, id).contentType(MediaType.APPLICATION_JSON).content(payload)
                            .header("X-Internal-API-Key", "isolated-payment-order-client"))
                    .andExpect(status().isNoContent());
        }
        verify(paymentReviews, times(1)).requireCommittedIntent(id, payment, proof, buyer, tenant);
        var stored = orders.findById(id).orElseThrow();
        assertEquals(OrderStatus.AWAITING_VERIFICATION, stored.getStatus());
        assertEquals(payment, stored.getReviewPaymentId());
        assertEquals(proof, stored.getReviewProofId());
        assertEquals(before + 1, outbox.count());

        for (String conflict : new String[]{reviewBody(payment, UUID.randomUUID(), buyer, tenant),
                reviewBody(UUID.randomUUID(), proof, buyer, tenant)}) {
            mvc.perform(post(route, id).contentType(MediaType.APPLICATION_JSON).content(conflict)
                            .header("X-Internal-API-Key", "isolated-payment-order-client"))
                    .andExpect(status().isConflict());
        }
        mvc.perform(post(route, id).contentType(MediaType.APPLICATION_JSON)
                        .content(reviewBody(payment, proof, UUID.randomUUID(), tenant))
                        .header("X-Internal-API-Key", "isolated-payment-order-client"))
                .andExpect(status().isNotFound());
        mvc.perform(post(route, id).contentType(MediaType.APPLICATION_JSON)
                        .content(reviewBody(payment, proof, buyer, UUID.randomUUID()))
                        .header("X-Internal-API-Key", "isolated-payment-order-client"))
                .andExpect(status().isForbidden());
        assertEquals(before + 1, outbox.count());
        verify(inventoryPayment, times(1)).holdForReview(reservation, tenant);
        verifyNoMoreInteractions(inventoryPayment);
    }

    @Test
    void unavailableIntentAndLegacyReviewLeaveOrdersUnchanged() {
        var order = orders.saveAndFlush(new OrderEntity(buyer, tenant, event, reservation));
        UUID payment = UUID.randomUUID();
        UUID proof = UUID.randomUUID();
        doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE))
                .when(paymentReviews).requireCommittedIntent(order.getId(), payment, proof, buyer, tenant);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(ResponseStatusException.class,
                () -> service.receivePaymentReview(order.getId(), payment, proof, buyer, tenant)).getStatusCode());
        var awaiting = orders.findById(order.getId()).orElseThrow();
        assertEquals(OrderStatus.AWAITING_PAYMENT, awaiting.getStatus());
        assertNull(awaiting.getReviewPaymentId());

        awaiting.submitProof("legacy-reference");
        orders.saveAndFlush(awaiting);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.receivePaymentReview(order.getId(), payment, proof, buyer, tenant)).getStatusCode());
        var legacy = orders.findById(order.getId()).orElseThrow();
        assertEquals(OrderStatus.AWAITING_VERIFICATION, legacy.getStatus());
        assertEquals("legacy-reference", legacy.getPaymentProofReference());
        assertNull(legacy.getReviewProofId());
        verifyNoInteractions(inventoryPayment);
    }

    @Test
    void concurrentReviewCallbacksCreateOnlyOneOutboxEntry() throws Exception {
        var order = orders.saveAndFlush(new OrderEntity(buyer, tenant, event, reservation));
        UUID payment = UUID.randomUUID();
        UUID proof = UUID.randomUUID();
        var ready = new CyclicBarrier(2);
        doAnswer(call -> {
            ready.await(8, TimeUnit.SECONDS);
            return null;
        }).when(paymentReviews).requireCommittedIntent(order.getId(), payment, proof, buyer, tenant);
        long before = outbox.count();
        var threads = Executors.newFixedThreadPool(2);
        try {
            var first = threads.submit(() -> service.receivePaymentReview(order.getId(), payment, proof, buyer, tenant));
            var second = threads.submit(() -> service.receivePaymentReview(order.getId(), payment, proof, buyer, tenant));
            first.get(12, TimeUnit.SECONDS);
            second.get(12, TimeUnit.SECONDS);
        } finally {
            threads.shutdownNow();
        }
        assertEquals(OrderStatus.AWAITING_VERIFICATION, orders.findById(order.getId()).orElseThrow().getStatus());
        assertEquals(before + 1, outbox.count());
        verify(inventoryPayment, atLeastOnce()).holdForReview(reservation, tenant);
        verifyNoMoreInteractions(inventoryPayment);
    }

    private static String reviewBody(UUID payment, UUID proof, UUID buyer, UUID tenant) {
        return """
                {"paymentId":"%s","proofId":"%s","buyerId":"%s","tenantId":"%s"}
                """.formatted(payment, proof, buyer, tenant);
    }

    private Reservation trustedReservation() {
        return new Reservation(reservation, event, tenant, buyer, 2, new BigDecimal("25.75"), "BTN",
                "RESERVED", Instant.now().plusSeconds(90));
    }

    private static String token(UUID user, String role) throws Exception {
        var claims = new JWTClaimsSet.Builder().issuer("yongdrel-auth").audience("yongdrel-api")
                .subject(user.toString()).claim("role", role)
                .expirationTime(Date.from(Instant.now().plusSeconds(300))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        jwt.sign(new RSASSASigner(keyPair.getPrivate()));
        return jwt.serialize();
    }
}
