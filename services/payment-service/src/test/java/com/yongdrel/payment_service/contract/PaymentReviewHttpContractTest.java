package com.yongdrel.payment_service.contract;

import com.sun.net.httpserver.HttpServer;
import com.yongdrel.payment_service.adapter.out.order.OrderReviewHandoffClient;
import com.yongdrel.payment_service.adapter.out.persistence.PaymentReviewHandoff.Identifiers;
import com.yongdrel.payment_service.adapter.out.proof.PaymentProofServiceAdapter;
import com.yongdrel.payment_service.application.port.PaymentProofValidationRequest;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class PaymentReviewHttpContractTest {
    private final UUID order = UUID.randomUUID();
    private final UUID payment = UUID.randomUUID();
    private final UUID proof = UUID.randomUUID();
    private final UUID buyer = UUID.randomUUID();
    private final UUID tenant = UUID.randomUUID();

    @Test
    void callbackUsesExactlyTheOrderReviewContractAndClassifiesFailures() throws Exception {
        HttpServer server = localServer();
        var responseStatus = new AtomicInteger(204);
        var received = new AtomicReference<String>();
        server.createContext("/internal/orders/" + order + "/payment-review", exchange -> {
            try (exchange) {
                if (!"POST".equals(exchange.getRequestMethod())
                        || !"isolated-order".equals(exchange.getRequestHeaders().getFirst("X-Internal-API-Key"))) {
                    exchange.sendResponseHeaders(401, -1);
                    return;
                }
                received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                exchange.sendResponseHeaders(responseStatus.get(), -1);
            }
        });
        server.start();
        try {
            var client = new OrderReviewHandoffClient(RestClient.builder(), url(server), "isolated-order");
            var ids = new Identifiers(order, payment, proof, buyer, tenant);
            assertNull(client.submit(ids).failureCode());
            var body = new ObjectMapper().readTree(received.get());
            assertEquals(4, body.size());
            assertEquals(payment.toString(), body.get("paymentId").asText());
            assertEquals(proof.toString(), body.get("proofId").asText());
            assertEquals(buyer.toString(), body.get("buyerId").asText());
            assertEquals(tenant.toString(), body.get("tenantId").asText());

            for (int transientStatus : new int[]{408, 429, 503}) {
                responseStatus.set(transientStatus);
                assertTrue(client.submit(ids).retryable());
            }
            for (int permanentStatus : new int[]{401, 403, 404, 409, 410}) {
                responseStatus.set(permanentStatus);
                var result = client.submit(ids);
                assertFalse(result.retryable());
                assertEquals("ORDER_HTTP_" + permanentStatus, result.failureCode());
            }
        } finally {
            server.stop(0);
        }
    }

    @Test
    void callbackTimeoutIsBoundedAndRetryable() throws Exception {
        HttpServer server = localServer();
        var release = new CountDownLatch(1);
        server.createContext("/", exchange -> {
            try (exchange) {
                release.await();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        try {
            var client = new OrderReviewHandoffClient(RestClient.builder(), url(server), "isolated-order");
            var result = assertTimeoutPreemptively(Duration.ofSeconds(7),
                    () -> client.submit(new Identifiers(order, payment, proof, buyer, tenant)));
            assertTrue(result.retryable());
            assertEquals("ORDER_TIMEOUT_OR_CONNECTION", result.failureCode());
        } finally {
            release.countDown();
            server.stop(0);
        }
    }

    @Test
    void proofMetadataMustMatchAllIdentifiersAndAllowOnlyReviewableProofStates() throws Exception {
        HttpServer server = localServer();
        var status = new AtomicReference<>("SUBMITTED");
        var proofTenant = new AtomicReference<>(tenant);
        var proofId = new AtomicReference<>(proof);
        server.createContext("/internal/payment-proofs/" + proof, exchange -> {
            try (exchange) {
                if (!"isolated-proof".equals(exchange.getRequestHeaders().getFirst("X-Internal-API-Key"))) {
                    exchange.sendResponseHeaders(401, -1);
                    return;
                }
                byte[] body = """
                        {"id":"%s","orderId":"%s","userId":"%s","tenantId":"%s","status":"%s","checksum":"fixture"}
                        """.formatted(proofId.get(), order, buyer, proofTenant.get(), status.get())
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        try {
            var client = new PaymentProofServiceAdapter(RestClient.builder(), url(server), "isolated-proof");
            var request = new PaymentProofValidationRequest(payment, order, buyer, proof, tenant);
            assertTrue(client.validate(request).active());
            var manual = new PaymentProofValidationRequest(payment, order, buyer, proof, tenant, true);
            assertFalse(client.validate(manual).active());
            status.set("ACCEPTED");
            assertTrue(client.validate(manual).active());
            assertTrue(client.validate(request).active());
            assertFalse(client.validate(new PaymentProofValidationRequest(payment, order, buyer, proof)).active());
            status.set("REJECTED");
            assertFalse(client.validate(request).active());
            assertFalse(client.validate(manual).active());
            status.set("SUBMITTED");
            proofTenant.set(UUID.randomUUID());
            assertFalse(client.validate(request).belongsToPayment());
            proofTenant.set(tenant);
            proofId.set(UUID.randomUUID());
            assertFalse(client.validate(request).belongsToPayment());
        } finally {
            server.stop(0);
        }
    }

    private static HttpServer localServer() throws Exception {
        return HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    private static String url(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }
}
