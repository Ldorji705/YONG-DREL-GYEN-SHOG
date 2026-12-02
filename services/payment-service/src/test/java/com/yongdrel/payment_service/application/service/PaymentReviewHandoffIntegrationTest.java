package com.yongdrel.payment_service.application.service;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.yongdrel.payment_service.adapter.out.order.OrderReviewHandoffClient;
import com.yongdrel.payment_service.adapter.out.order.OrderReviewHandoffClient.Result;
import com.yongdrel.payment_service.adapter.out.persistence.*;
import com.yongdrel.payment_service.application.port.*;
import com.yongdrel.payment_service.config.PaymentFlywayConfig;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.mysql.MySQLContainer;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "RUN_PAYMENT_REVIEW_MYSQL_TESTS", matches = "true")
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.jwt.issuer=yongdrel-auth", "app.jwt.audience=yongdrel-api",
        "app.internal.payment-proof-api-key=isolated-proof",
        "app.internal.payment-api-key=isolated-payment",
        "app.internal.payment-review-read-api-key=isolated-review-reader",
        "app.internal.order-api-key=isolated-order", "app.internal.event-api-key=isolated-event",
        "app.services.order-url=http://127.0.0.1:1", "app.services.event-url=http://127.0.0.1:1",
        "app.services.payment-proof-url=http://127.0.0.1:1",
        "spring.rabbitmq.host=127.0.0.1", "spring.rabbitmq.port=1",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "app.outbox.dispatcher.enabled=false", "app.payment-review.worker.enabled=false"
})
class PaymentReviewHandoffIntegrationTest {
    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
            .withEnv("MYSQL_ROOT_HOST", "%")
            .withTmpFs(Map.of("/var/lib/mysql", "rw"));
    @TempDir static Path temp;
    private static KeyPair keyPair;

    private final UUID order = UUID.randomUUID();
    private final UUID buyer = UUID.randomUUID();
    private final UUID tenant = UUID.randomUUID();
    private final UUID event = UUID.randomUUID();

    @Autowired PaymentApplicationService service;
    @Autowired DataSource dataSource;
    @Autowired ManualPaymentVerificationService manual;
    @Autowired ManualOrganizerApprovalService manualApproval;
    @Autowired PaymentRepository payments;
    @Autowired PaymentReviewHandoffRepository handoffs;
    @Autowired PaymentReviewHandoffService leases;
    @Autowired PaymentOutboxRepository outbox;
    @Autowired WebApplicationContext web;
    @Autowired FilterChainProxy security;
    @MockitoBean OrderServicePort orders;
    @MockitoBean PaymentProofValidationPort proofs;
    @MockitoBean EventOwnershipVerificationPort ownership;
    @MockitoBean OrderPaymentStatePort orderState;

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keyPair = generator.generateKeyPair();
        Path pem = temp.resolve("public.pem");
        Files.writeString(pem, "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(keyPair.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----\n");
        MYSQL.start();
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.security.oauth2.resourceserver.jwt.public-key-location", () -> pem.toUri().toString());
    }

    @BeforeEach
    void resetIntents() {
        handoffs.deleteAllInBatch();
    }

    @AfterAll
    static void stop() {
        MYSQL.stop();
    }

    @Test
    void cleanSpringStartupAppliesBaselineThenHandoffBeforeHibernateValidation() {
        var db = new JdbcTemplate(dataSource);
        assertEquals(List.of("B2__create_payment_baseline.sql", "V3__create_payment_review_handoff.sql",
                "V4__create_manual_payment_approval.sql", "V5__create_event_payment_qr.sql",
                "V6__allow_payment_attempt_history.sql"),
                db.queryForList("SELECT script FROM flyway_schema_history WHERE version IS NOT NULL "
                        + "AND success = 1 ORDER BY installed_rank", String.class));
        new PaymentFlywayConfig().paymentMigrationStrategy(false).migrate(fixtureFlyway(dataSource));
        assertEquals(1, db.queryForObject("""
                SELECT COUNT(*) FROM information_schema.referential_constraints
                WHERE constraint_schema = DATABASE() AND constraint_name = 'fk_review_payment'
                """, Integer.class));
    }

    @Test
    void verifiedLegacySchemaAdoptsWithoutReplayingV1V2OrChangingRecords() throws Exception {
        var legacy = disposablePaymentSchema("adopt");
        var db = new JdbcTemplate(legacy);
        // Hibernate-generated unique index names differ from the clean B2 definitions.
        db.execute("ALTER TABLE payments RENAME INDEX uk_payment_provider_reference TO legacy_reference_unique");
        db.execute("ALTER TABLE payment_outbox RENAME INDEX uk_payment_outbox_payment TO legacy_outbox_unique");
        String paymentHex = "1169944e18574ce9aae9e530f750e046";
        String orderHex = "0901c3a14cad4b34910feaab65be75df";
        String userHex = "7ab162855cd045ca920d15adc865f074";
        db.update("""
                INSERT INTO payments(id, amount, created_at, currency, lottery_event_id, order_id,
                    quantity, status, updated_at, user_id)
                VALUES(UNHEX(?), 50.00, UTC_TIMESTAMP(6), 'BTN', UNHEX(?), UNHEX(?), 2,
                    'PENDING', UTC_TIMESTAMP(6), UNHEX(?))
                """, paymentHex, orderHex, orderHex, userHex);
        db.update("""
                INSERT INTO payment_outbox(id, created_at, event_type, payload, payment_id, published)
                VALUES(UNHEX(?), UTC_TIMESTAMP(6), 'payment.confirmed', '{}', UNHEX(?), 1)
                """, orderHex, paymentHex);
        var originalPayments = db.queryForList("SELECT HEX(id), HEX(order_id), HEX(user_id), amount, status, "
                + "created_at, updated_at, tenant_id FROM payments");
        var originalOutbox = db.queryForList("SELECT HEX(id), HEX(payment_id), payload, published, created_at FROM payment_outbox");
        Flyway flyway = fixtureFlyway(legacy);
        var strategy = new PaymentFlywayConfig().paymentMigrationStrategy(true);

        strategy.migrate(flyway);
        new PaymentFlywayConfig().paymentMigrationStrategy(false).migrate(flyway);

        assertEquals(List.of("BASELINE", "SQL", "SQL", "SQL", "SQL"), db.queryForList(
                "SELECT type FROM flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank", String.class));
        assertEquals(List.of("2", "3", "4", "5", "6"), db.queryForList(
                "SELECT version FROM flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank", String.class));
        assertEquals(originalPayments, db.queryForList("SELECT HEX(id), HEX(order_id), HEX(user_id), amount, status, "
                + "created_at, updated_at, tenant_id FROM payments"));
        assertEquals(originalOutbox, db.queryForList("SELECT HEX(id), HEX(payment_id), payload, published, created_at FROM payment_outbox"));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM payment_review_handoff", Integer.class));
    }

    @Test
    void legacyAdoptionRequiresOptInAndRejectsMaterialDriftBeforeWritingHistory() throws Exception {
        var legacy = disposablePaymentSchema("drift");
        var db = new JdbcTemplate(legacy);
        var migration = fixtureFlyway(legacy);
        var config = new PaymentFlywayConfig();
        assertThrows(IllegalStateException.class, () -> config.paymentMigrationStrategy(false).migrate(migration));
        db.execute("ALTER TABLE payments DROP INDEX uk_payment_order");
        assertThrows(IllegalStateException.class, () -> config.paymentMigrationStrategy(true).migrate(migration));
        assertEquals(0, db.queryForObject("""
                SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()
                  AND table_name IN ('flyway_schema_history', 'payment_review_handoff')
                """, Integer.class));
    }

    @Test
    void emptyHistoryOnAnExistingSchemaCannotTriggerHistoricalDdl() throws Exception {
        var legacy = disposablePaymentSchema("unmarked");
        var db = new JdbcTemplate(legacy);
        db.execute("CREATE TABLE flyway_schema_history (version VARCHAR(50), type VARCHAR(20),"
                + " script VARCHAR(100), success BIT)");
        var config = new PaymentFlywayConfig();
        IllegalStateException rejected = assertThrows(IllegalStateException.class,
                () -> config.paymentMigrationStrategy(true).migrate(fixtureFlyway(legacy)));
        assertTrue(rejected.getMessage().contains("lacks a version 2 baseline"));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM flyway_schema_history", Integer.class));
    }

    private static DataSource disposablePaymentSchema(String label) throws Exception {
        String name = "payment_" + label;
        var result = MYSQL.execInContainer("sh", "-c",
                "MYSQL_PWD=\"$MYSQL_ROOT_PASSWORD\" exec mysql -uroot -e \"$1\"", "sh",
                "CREATE DATABASE " + name);
        assertEquals(0, result.getExitCode());
        var source = new DriverManagerDataSource("jdbc:mysql://" + MYSQL.getHost() + ":"
                + MYSQL.getMappedPort(3306) + "/" + name + "?useSSL=false&allowPublicKeyRetrieval=true",
                "root", MYSQL.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/B2__create_payment_baseline.sql"))
                .execute(source);
        return source;
    }

    private static Flyway fixtureFlyway(DataSource data) {
        return Flyway.configure().dataSource(data).baselineVersion("2").baselineOnMigrate(false).load();
    }

    @Test
    void buyerWithoutTenantCreatesPaymentAndCrossBuyerIsDenied() throws Exception {
        when(orders.getOrder(order)).thenReturn(trusted(new BigDecimal("20.00")));
        var mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        String body = "{\"orderId\":\"" + order + "\"}";
        mvc.perform(post("/api/payments").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/payments").contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("Authorization", "Bearer " + token(buyer)))
                .andExpect(status().isOk());
        var saved = payments.findFirstByOrderIdOrderByAttemptNumberDesc(order).orElseThrow();
        assertEquals(tenant, saved.getTenantId());
        assertEquals(new BigDecimal("20.00"), saved.getAmount());
        mvc.perform(post("/api/payments").contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("Authorization", "Bearer " + token(UUID.randomUUID())))
                .andExpect(status().isNotFound());
        assertEquals(0, handoffs.count());
        assertTrue(outbox.findAll().stream().noneMatch(row -> row.getPaymentId().equals(payments.findFirstByOrderIdOrderByAttemptNumberDesc(order).orElseThrow().getId())));
    }

    @Test
    void qrUploadReviewAndBuyerQrRoutesReachTheirControllersInsteadOfDenyAll() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        when(ownership.ownsEvent(any())).thenReturn(true);
        String organizer = "Bearer " + token(UUID.randomUUID(), "ORGANIZER");
        var notAnImage = new org.springframework.mock.web.MockMultipartFile("file", "qr.png", "image/png", new byte[]{1, 2, 3});

        // 400 = the controller ran and rejected the image (previously 403 from denyAll).
        mvc.perform(multipart("/api/payments/events/" + event + "/payment-qr").file(notAnImage)
                        .param("tenantId", tenant.toString()).header("Authorization", organizer))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/payments/review/order/" + UUID.randomUUID()).header("Authorization", organizer))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/payments/" + UUID.randomUUID() + "/payment-qr")
                        .header("Authorization", "Bearer " + token(buyer)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/payments/review/order/" + UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void paymentAndHistoryReadsAreScopedToTheJwtSubjectAndReturnOldestFirst() throws Exception {
        UUID proof = UUID.randomUUID();
        PaymentEntity first = new PaymentEntity(order, event, buyer, tenant, 2,
                new BigDecimal("20.00"), "BTN", 1);
        first.markPendingVerification(proof);
        first.markRejected(UUID.randomUUID(), "Proof does not show the transfer");
        PaymentEntity second = new PaymentEntity(order, event, buyer, tenant, 2,
                new BigDecimal("20.00"), "BTN", 2);
        payments.saveAllAndFlush(List.of(first, second));

        var mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        String otherUser = token(UUID.randomUUID());
        mvc.perform(get("/api/payments/{paymentId}", first.getId())
                        .header("Authorization", "Bearer " + otherUser))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/payments/order/{orderId}", order)
                        .header("Authorization", "Bearer " + otherUser))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/payments/order/{orderId}/history", order)
                        .header("Authorization", "Bearer " + otherUser))
                .andExpect(status().isNotFound());

        String owner = token(buyer);
        mvc.perform(get("/api/payments/order/{orderId}/history", order)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(first.getId().toString()))
                .andExpect(jsonPath("$[0].rejectionReason").value("Proof does not show the transfer"))
                .andExpect(jsonPath("$[1].id").value(second.getId().toString()))
                .andExpect(jsonPath("$[1].rejectionReason").value(org.hamcrest.Matchers.nullValue()));
        mvc.perform(get("/api/payments/order/{orderId}", order)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(second.getId().toString()))
                .andExpect(jsonPath("$.rejectionReason").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void rejectedAttemptCanBeRetriedOnceAndTheNewPendingAttemptIsIdempotent() {
        PaymentEntity rejected = new PaymentEntity(order, event, buyer, tenant, 2,
                new BigDecimal("20.00"), "BTN", 1);
        rejected.markPendingVerification(UUID.randomUUID());
        rejected.markRejected(UUID.randomUUID(), "Proof does not show the transfer");
        payments.saveAndFlush(rejected);
        when(orders.getOrder(order)).thenReturn(trusted(new BigDecimal("20.00")));

        var firstResponse = service.initiatePayment(order, buyer);
        var replay = service.initiatePayment(order, buyer);

        assertNotEquals(rejected.getId(), firstResponse.id());
        assertEquals(firstResponse.id(), replay.id());
        assertEquals(2, payments.findAllByOrderIdAndUserIdOrderByAttemptNumberAsc(order, buyer).size());
        assertEquals(2, payments.findFirstByOrderIdOrderByAttemptNumberDesc(order).orElseThrow().getAttemptNumber());
        verify(orders, times(1)).getOrder(order);
    }

    @Test
    void concurrentMatchingInitiationsReturnSamePaymentAndConflictingSnapshotsFail() throws Exception {
        var barrier = new CyclicBarrier(2);
        when(orders.getOrder(order)).thenAnswer(call -> {
            barrier.await(5, TimeUnit.SECONDS);
            return trusted(new BigDecimal("20.00"));
        });
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> service.initiatePayment(order, buyer));
            var second = pool.submit(() -> service.initiatePayment(order, buyer));
            assertEquals(first.get(10, TimeUnit.SECONDS).id(), second.get(10, TimeUnit.SECONDS).id());

            UUID otherOrder = UUID.randomUUID();
            var count = new AtomicInteger();
            var otherBarrier = new CyclicBarrier(2);
            when(orders.getOrder(otherOrder)).thenAnswer(call -> {
                var amount = BigDecimal.valueOf(20 + count.getAndIncrement());
                otherBarrier.await(5, TimeUnit.SECONDS);
                return new TrustedOrder(otherOrder, event, buyer, 2, amount, "BTN", "AWAITING_PAYMENT", tenant);
            });
            Callable<HttpStatus> conflicting = () -> {
                try {
                    service.initiatePayment(otherOrder, buyer);
                    return HttpStatus.OK;
                } catch (ResponseStatusException ex) {
                    return HttpStatus.valueOf(ex.getStatusCode().value());
                }
            };
            var a = pool.submit(conflicting);
            var b = pool.submit(conflicting);
            assertEquals(Set.of(HttpStatus.OK, HttpStatus.CONFLICT),
                    Set.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void scopedReadReturnsOnlyEligibleCommittedIntentAndDoesNotEnrollLegacyPayments() throws Exception {
        var pending = attach();
        var mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        String path = "/internal/payments/{id}/review-intent";
        mvc.perform(get(path, pending.getId())).andExpect(status().isUnauthorized());
        mvc.perform(get(path, pending.getId()).header("X-Internal-API-Key", "isolated-proof"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(path, pending.getId()).header("X-Internal-API-Key", "isolated-review-reader"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$.paymentId").value(pending.getId().toString()))
                .andExpect(jsonPath("$.orderId").value(order.toString()))
                .andExpect(jsonPath("$.buyerId").value(buyer.toString()))
                .andExpect(jsonPath("$.tenantId").value(tenant.toString()))
                .andExpect(jsonPath("$.proofId").value(pending.getPaymentProofId().toString()));

        var legacy = new PaymentEntity(UUID.randomUUID(), event, buyer, tenant, 1, BigDecimal.TEN, "BTN");
        UUID proof = UUID.randomUUID();
        legacy.markPendingVerification(proof);
        payments.saveAndFlush(legacy);
        service.submitPaymentProof(legacy.getId(), buyer, proof);
        mvc.perform(get(path, legacy.getId()).header("X-Internal-API-Key", "isolated-review-reader"))
                .andExpect(status().isNotFound());
        assertEquals(1, handoffs.count());
        assertTrue(outbox.findAll().stream().noneMatch(row -> row.getPaymentId().equals(payments.findFirstByOrderIdOrderByAttemptNumberDesc(order).orElseThrow().getId())));
    }

    @Test
    void concurrentClaimsAndCrashRecoveryUseOneLeaseAndSameIdentifiers() throws Exception {
        var payment = attach();
        var now = Instant.now().plusSeconds(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> leases.claim(now));
            var b = pool.submit(() -> leases.claim(now));
            var candidates = List.of(a.get(8, TimeUnit.SECONDS), b.get(8, TimeUnit.SECONDS));
            assertEquals(1, candidates.stream().filter(Optional::isPresent).count());
            var first = candidates.stream().flatMap(Optional::stream).findFirst().orElseThrow();
            assertTrue(leases.claim(now.plusSeconds(29)).isEmpty());

            // Order committed on the first request, but Payment never recorded completion.
            var replay = leases.claim(now.plusSeconds(31)).orElseThrow();
            assertEquals(first.identifiers(), replay.identifiers());
            assertNotEquals(first.token(), replay.token());
            leases.finish(first, "STALE_CLAIM", false, now.plusSeconds(31));
            assertTrue(service.committedReviewIntent(payment.getId()).isPresent());
            leases.finish(replay, null, false, now.plusSeconds(32));
            assertTrue(leases.claim(now.plusSeconds(90)).isEmpty());
            assertTrue(outbox.findAll().stream().noneMatch(row -> row.getPaymentId().equals(payments.findFirstByOrderIdOrderByAttemptNumberDesc(order).orElseThrow().getId())));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void workerDoesNotHoldATransactionAndRecordsBackoffAndPermanentFailure() {
        var payment = attach();
        var orderClient = mock(OrderReviewHandoffClient.class);
        when(orderClient.submit(any())).thenAnswer(call -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            return new Result("ORDER_TIMEOUT_OR_CONNECTION", true);
        });
        new PaymentReviewHandoffWorker(leases, service, orderClient).dispatch();
        Instant now = Instant.now();
        assertTrue(leases.claim(now).isEmpty());
        var retry = leases.claim(now.plusSeconds(6)).orElseThrow();
        assertEquals(payment.getId(), retry.identifiers().paymentId());
        leases.finish(retry, "ORDER_HTTP_409", false, now.plusSeconds(6));
        assertTrue(leases.claim(now.plusSeconds(600)).isEmpty());
        assertTrue(service.committedReviewIntent(payment.getId()).isEmpty());
        assertTrue(outbox.findAll().stream().noneMatch(row -> row.getPaymentId().equals(payments.findFirstByOrderIdOrderByAttemptNumberDesc(order).orElseThrow().getId())));
    }

    @Test
    void durableHandoffDoesNotEnableApprovalOrRejection() {
        var payment = attach();
        UUID organizer = UUID.randomUUID();
        when(ownership.ownsEvent(any())).thenReturn(true);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> manual.approve(payment.getId(), organizer, tenant)).getStatusCode());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> manual.reject(payment.getId(), organizer, tenant, "test")).getStatusCode());
        assertEquals("PENDING_VERIFICATION", payments.findById(payment.getId()).orElseThrow().getStatus().name());
        assertTrue(outbox.findAll().stream().noneMatch(row -> row.getPaymentId().equals(payments.findFirstByOrderIdOrderByAttemptNumberDesc(order).orElseThrow().getId())));
    }

    @Test
    void organizerWithoutTenantClaimCanRejectDeliveredReviewOnlyOnce() throws Exception {
        var payment = attach();
        Instant now = Instant.now().plusSeconds(1);
        leases.finish(leases.claim(now).orElseThrow(), null, false, now);
        UUID organizer = UUID.randomUUID();
        when(ownership.ownsEvent(new EventOwnershipVerificationRequest(event, organizer, tenant))).thenReturn(true);
        var mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        String endpoint = "/api/payments/{id}/reject";
        String request = "{\"reason\":\"Transfer was not received\"}";
        mvc.perform(post(endpoint, payment.getId()).contentType(MediaType.APPLICATION_JSON).content(request)
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ORGANIZER")))
                .andExpect(status().isForbidden());
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(endpoint, payment.getId()).contentType(MediaType.APPLICATION_JSON).content(request)
                            .header("Authorization", "Bearer " + token(organizer, "ORGANIZER")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
        }
        verify(orderState).failed(order, tenant);
        verifyNoMoreInteractions(orderState);
        assertTrue(outbox.findAll().stream().noneMatch(row -> row.getPaymentId().equals(payments.findFirstByOrderIdOrderByAttemptNumberDesc(order).orElseThrow().getId())));
    }

    @Test
    void authenticatedOrganizerAttestsOnceAndPublishesExistingConfirmationEvent() throws Exception {
        var payment = deliveredPayment();
        UUID organizer = UUID.randomUUID();
        allowManualProof(payment, organizer);
        var mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        String path = "/api/payments/{id}/manual-approve";
        mvc.perform(post(path, payment.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transferReceived\":true}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(path, payment.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transferReceived\":true}")
                        .header("Authorization", "Bearer " + token(buyer, "USER")))
                .andExpect(status().isForbidden());
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(path, payment.getId()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"transferReceived\":true}")
                            .header("Authorization", "Bearer " + token(organizer, "ORGANIZER")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        }
        verify(orderState).confirmed(order, tenant, payment.getId());
        var db = new JdbcTemplate(dataSource);
        assertEquals("MANUALLY_VERIFIED", db.queryForObject(
                "SELECT verification_method FROM manual_payment_approval WHERE payment_id=UNHEX(?)",
                String.class, payment.getId().toString().replace("-", "")));
        var eventRow = outbox.findAll().stream().filter(row -> row.getPaymentId().equals(payment.getId()))
                .toList();
        assertEquals(1, eventRow.size());
        assertEquals("payment.confirmed", eventRow.get(0).getEventType());
        var event = new tools.jackson.databind.ObjectMapper().readTree(eventRow.get(0).getPayload());
        assertEquals(payment.getId().toString(), event.get("paymentId").asText());
        assertEquals(order.toString(), event.get("orderId").asText());
        assertEquals(buyer.toString(), event.get("userId").asText());
        assertEquals(payment.getLotteryEventId().toString(), event.get("lotteryEventId").asText());
        assertEquals(payment.getQuantity().intValue(), event.get("quantity").asInt());
    }

    @Test
    void manualApprovalRejectsUnownedAndUnacceptedProofBeforeDownstreamCalls() {
        var payment = deliveredPayment();
        UUID organizer = UUID.randomUUID();
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> manualApproval.approve(payment.getId(), organizer, true)).getStatusCode());

        when(ownership.ownsEvent(new EventOwnershipVerificationRequest(event, organizer, tenant))).thenReturn(true);
        when(proofs.validate(new PaymentProofValidationRequest(payment.getId(), order, buyer,
                payment.getPaymentProofId(), tenant, true))).thenReturn(
                        new PaymentProofValidationResult(false, false, false, false, false),
                        new PaymentProofValidationResult(true, true, true, false, true));
        for (int attempt = 0; attempt < 2; attempt++) {
            assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                    () -> manualApproval.approve(payment.getId(), organizer, true)).getStatusCode());
        }
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> manualApproval.approve(payment.getId(), organizer, false)).getStatusCode());
        verifyNoInteractions(orderState);
        assertTrue(outbox.findAll().stream().noneMatch(row -> row.getPaymentId().equals(payment.getId())));
    }

    @Test
    void expiredInventoryNeverPublishesAConfirmation() {
        var payment = deliveredPayment();
        UUID organizer = UUID.randomUUID();
        allowManualProof(payment, organizer);
        doThrow(new ResponseStatusException(HttpStatus.GONE))
                .when(orderState).confirmed(order, tenant, payment.getId());
        for (int attempt = 0; attempt < 2; attempt++) {
            assertEquals(HttpStatus.GONE, assertThrows(ResponseStatusException.class,
                    () -> manualApproval.approve(payment.getId(), organizer, true)).getStatusCode());
        }
        assertEquals("PENDING_VERIFICATION", payments.findById(payment.getId()).orElseThrow().getStatus().name());
        assertTrue(outbox.findAll().stream().noneMatch(row -> row.getPaymentId().equals(payment.getId())));
    }

    @Test
    void orderCallbackFailureRetainsAttestationAndRetryCanRecover() {
        var payment = deliveredPayment();
        UUID organizer = UUID.randomUUID();
        allowManualProof(payment, organizer);
        doAnswer(invocation -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }).doNothing().when(orderState).confirmed(order, tenant, payment.getId());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(ResponseStatusException.class,
                () -> manualApproval.approve(payment.getId(), organizer, true)).getStatusCode());
        assertEquals("PENDING_VERIFICATION", payments.findById(payment.getId()).orElseThrow().getStatus().name());
        assertTrue(outbox.findAll().stream().noneMatch(row -> row.getPaymentId().equals(payment.getId())));
        assertEquals("CONFIRMED", manualApproval.approve(payment.getId(), organizer, true).status().name());
        verify(proofs).validate(new PaymentProofValidationRequest(payment.getId(), order, buyer,
                payment.getPaymentProofId(), tenant, true));
    }

    private PaymentEntity deliveredPayment() {
        var payment = attach();
        Instant now = Instant.now().plusSeconds(1);
        leases.finish(leases.claim(now).orElseThrow(), null, false, now);
        return payment;
    }

    private void allowManualProof(PaymentEntity payment, UUID organizer) {
        when(ownership.ownsEvent(new EventOwnershipVerificationRequest(event, organizer, tenant))).thenReturn(true);
        when(proofs.validate(new PaymentProofValidationRequest(payment.getId(), order, buyer,
                payment.getPaymentProofId(), tenant, true)))
                .thenReturn(new PaymentProofValidationResult(true, true, true, true, true));
    }

    private PaymentEntity attach() {
        when(orders.getOrder(order)).thenReturn(trusted(new BigDecimal("20.00")));
        service.initiatePayment(order, buyer);
        UUID proof = UUID.randomUUID();
        var payment = payments.findFirstByOrderIdOrderByAttemptNumberDesc(order).orElseThrow();
        when(proofs.validate(new PaymentProofValidationRequest(payment.getId(), order, buyer, proof, tenant)))
                .thenReturn(new PaymentProofValidationResult(true, true, true, true, true));
        service.submitPaymentProof(payment.getId(), buyer, proof);
        return payments.findById(payment.getId()).orElseThrow();
    }

    private TrustedOrder trusted(BigDecimal amount) {
        return new TrustedOrder(order, event, buyer, 2, amount, "BTN", "AWAITING_PAYMENT", tenant);
    }

    private static String token(UUID buyer) throws Exception {
        return token(buyer, "USER");
    }

    private static String token(UUID buyer, String role) throws Exception {
        var claims = new JWTClaimsSet.Builder().issuer("yongdrel-auth").audience("yongdrel-api")
                .subject(buyer.toString()).claim("role", role)
                .expirationTime(Date.from(Instant.now().plusSeconds(300))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        jwt.sign(new RSASSASigner(keyPair.getPrivate()));
        return jwt.serialize();
    }
}
