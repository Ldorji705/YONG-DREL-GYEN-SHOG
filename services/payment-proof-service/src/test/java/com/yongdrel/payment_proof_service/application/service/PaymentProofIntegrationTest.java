package com.yongdrel.payment_proof_service.application.service;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.yongdrel.payment_proof_service.adapter.out.persistence.PaymentProofEntity;
import com.yongdrel.payment_proof_service.adapter.out.persistence.PaymentProofRepository;
import com.yongdrel.payment_proof_service.adapter.out.tenant.TenantOwnershipClient;
import com.yongdrel.payment_proof_service.application.port.OrderOwnershipPort;
import com.yongdrel.payment_proof_service.application.port.OrderOwnershipPort.OrderDetails;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockPart;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.mysql.MySQLContainer;

import java.nio.charset.StandardCharsets;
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

@EnabledIfEnvironmentVariable(named = "RUN_PROOF_MYSQL_TESTS", matches = "true")
@SpringBootTest(properties = {
        "app.services.order-url=http://127.0.0.1:1",
        "app.internal.order-api-key=isolated-order",
        "app.internal.api-key=isolated-legacy",
        "app.internal.payment-metadata-read-api-key=isolated-metadata",
        "app.internal.order-reference-read-api-key=isolated-reference"
})
class PaymentProofIntegrationTest {
    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
            .withTmpFs(Map.of("/var/lib/mysql", "rw"));
    @TempDir static Path temp;
    private static KeyPair keyPair;
    @Autowired WebApplicationContext context;
    @Autowired FilterChainProxy security;
    @Autowired PaymentProofRepository proofs;
    @Autowired PaymentProofService service;
    @MockitoBean OrderOwnershipPort orders;
    @MockitoBean TenantOwnershipClient tenants;

    private final UUID order = UUID.randomUUID();
    private final UUID buyer = UUID.randomUUID();
    private final UUID tenant = UUID.randomUUID();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keyPair = generator.generateKeyPair();
        Path pem = temp.resolve("public.pem");
        String encoded = Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(keyPair.getPublic().getEncoded());
        Files.writeString(pem, "-----BEGIN PUBLIC KEY-----\n" + encoded + "\n-----END PUBLIC KEY-----\n");
        MYSQL.start();
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.security.oauth2.resourceserver.jwt.public-key-location", () -> pem.toUri().toString());
        registry.add("app.storage.root", () -> temp.resolve("uploads").toString());
    }

    @AfterAll
    static void stopContainer() {
        MYSQL.stop();
    }

    @Test
    void buyerWithoutTenantUploadsReplaysAndDownloadsOnlyTheirProof() throws Exception {
        when(orders.find(order)).thenReturn(new OrderDetails(order, buyer, tenant, "AWAITING_PAYMENT"));
        var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        String buyerToken = token(buyer, "USER");
        long before = proofs.count();
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(multipart("/api/payment-proofs").file(PaymentProofServiceTest.pdf("original"))
                            .part(jsonPart("orderId", "\"" + order + "\""))
                            .part(new MockPart("idempotencyKey", "retry".getBytes(StandardCharsets.UTF_8)))
                            .header("Authorization", "Bearer " + buyerToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.tenantId").value(tenant.toString()))
                    .andExpect(jsonPath("$.status").value("SUBMITTED"));
        }
        assertEquals(before + 1, proofs.count());
        var proof = proofs.findByTenantIdAndUserIdAndIdempotencyKey(tenant, buyer, "retry").orElseThrow();
        mvc.perform(multipart("/api/payment-proofs").file(PaymentProofServiceTest.pdf("changed"))
                        .part(jsonPart("orderId", "\"" + order + "\""))
                        .part(new MockPart("idempotencyKey", "retry".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/payment-proofs/{id}/download", proof.getId())
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andExpect(content().bytes(PaymentProofServiceTest.pdf("original").getBytes()));
        mvc.perform(get("/api/payment-proofs/{id}/download", proof.getId())
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "USER")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/payment-proofs/{id}/download", proof.getId())
                        .header("X-Internal-API-Key", "isolated-metadata"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void organizerRequiresTenantOwnershipAndExistingFileIsUnchanged() throws Exception {
        when(orders.find(order)).thenReturn(new OrderDetails(order, buyer, tenant, "AWAITING_VERIFICATION"));
        byte[] bytes = PaymentProofServiceTest.pdf("legacy").getBytes();
        String storedName = UUID.randomUUID() + ".pdf";
        Path existing = temp.resolve("uploads").resolve(storedName);
        Files.write(existing, bytes);
        var proof = proofs.saveAndFlush(new PaymentProofEntity(order, buyer, tenant, "legacy", storedName,
                "existing.pdf", "application/pdf", "a".repeat(64)));
        var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        UUID outsider = UUID.randomUUID();
        String outsiderToken = token(outsider, "ORGANIZER");
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
                .when(tenants).requireOwnership(tenant, outsider, outsiderToken);
        mvc.perform(get("/api/payment-proofs/{id}/download", proof.getId())
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/payment-proofs/{id}", proof.getId()).param("accepted", "true")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/payment-proofs/{id}", proof.getId()).param("accepted", "true")
                        .header("X-Internal-API-Key", "isolated-reference"))
                .andExpect(status().isUnauthorized());
        assertEquals("SUBMITTED", proofs.findById(proof.getId()).orElseThrow().getStatus().name());

        UUID owner = UUID.randomUUID();
        String ownerToken = token(owner, "ORGANIZER");
        mvc.perform(get("/api/payment-proofs/{id}/download", proof.getId())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk()).andExpect(content().bytes(bytes));
        mvc.perform(patch("/api/payment-proofs/{id}", proof.getId()).param("accepted", "true")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACCEPTED"));
        verify(tenants, times(2)).requireOwnership(tenant, owner, ownerToken);
        assertArrayEquals(bytes, Files.readAllBytes(existing));
    }

    @Test
    void internalReadKeysAreScopedAndKeepLegacyContracts() throws Exception {
        var proof = proofs.saveAndFlush(new PaymentProofEntity(order, buyer, tenant, "ref", "sentinel.pdf",
                "sentinel.pdf", "application/pdf", "b".repeat(64)));
        var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        for (String key : new String[]{"isolated-metadata", "isolated-legacy"}) {
            mvc.perform(get("/internal/payment-proofs/{id}", proof.getId()).header("X-Internal-API-Key", key))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(proof.getId().toString()))
                    .andExpect(jsonPath("$.orderId").value(order.toString()))
                    .andExpect(jsonPath("$.userId").value(buyer.toString()))
                    .andExpect(jsonPath("$.tenantId").value(tenant.toString()))
                    .andExpect(jsonPath("$.status").value("SUBMITTED"))
                    .andExpect(jsonPath("$.checksum").value("b".repeat(64)));
        }
        mvc.perform(get("/internal/payment-proofs/{id}", proof.getId()).header("X-Internal-API-Key", "isolated-reference"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/payment-proofs/{id}", proof.getId())).andExpect(status().isUnauthorized());

        for (String key : new String[]{"isolated-reference", "isolated-legacy"}) {
            mvc.perform(get("/internal/payment-proofs/verify-reference").param("orderId", order.toString())
                            .param("tenantId", tenant.toString()).param("reference", "ref")
                            .header("X-Internal-API-Key", key))
                    .andExpect(status().isOk()).andExpect(content().string("true"));
        }
        mvc.perform(get("/internal/payment-proofs/verify-reference").param("orderId", order.toString())
                        .param("tenantId", tenant.toString()).param("reference", "ref")
                        .header("X-Internal-API-Key", "isolated-metadata"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void concurrentMatchingUploadsKeepOneRowAndOneFile() throws Exception {
        var ready = new CyclicBarrier(2);
        when(orders.find(order)).thenAnswer(call -> {
            ready.await(5, TimeUnit.SECONDS);
            return new OrderDetails(order, buyer, tenant, "AWAITING_PAYMENT");
        });
        long recordsBefore = proofs.count();
        long filesBefore;
        try (var files = Files.list(temp.resolve("uploads"))) {
            filesBefore = files.count();
        }
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> service.submit(order, buyer, "parallel", PaymentProofServiceTest.pdf("same")));
            var second = pool.submit(() -> service.submit(order, buyer, "parallel", PaymentProofServiceTest.pdf("same")));
            assertEquals(first.get(10, TimeUnit.SECONDS).getId(), second.get(10, TimeUnit.SECONDS).getId());
        } finally {
            pool.shutdownNow();
        }
        assertEquals(recordsBefore + 1, proofs.count());
        try (var files = Files.list(temp.resolve("uploads"))) {
            assertEquals(filesBefore + 1, files.count());
        }
    }

    private static MockPart jsonPart(String name, String text) {
        var part = new MockPart(name, text.getBytes(StandardCharsets.UTF_8));
        part.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return part;
    }

    private static String token(UUID subject, String role) throws Exception {
        var claims = new JWTClaimsSet.Builder().issuer("yongdrel-auth").audience("yongdrel-api")
                .subject(subject.toString()).claim("role", role)
                .expirationTime(Date.from(Instant.now().plusSeconds(300))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        jwt.sign(new RSASSASigner(keyPair.getPrivate()));
        return jwt.serialize();
    }
}
