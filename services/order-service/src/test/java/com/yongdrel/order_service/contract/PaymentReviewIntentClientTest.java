package com.yongdrel.order_service.contract;

import com.sun.net.httpserver.HttpServer;
import com.yongdrel.order_service.adapter.out.payment.PaymentReviewIntentClient;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PaymentReviewIntentClientTest {
    @Test
    void requiresAuthenticatedReadBackAndMatchingPersistedIdentifiers() throws Exception {
        UUID order = UUID.randomUUID();
        UUID payment = UUID.randomUUID();
        UUID proof = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        UUID tenant = UUID.randomUUID();
        byte[] intent = """
                {"orderId":"%s","paymentId":"%s","proofId":"%s","buyerId":"%s","tenantId":"%s"}
                """.formatted(order, payment, proof, buyer, tenant).getBytes(StandardCharsets.UTF_8);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/payments/" + payment + "/review-intent", exchange -> {
            try (exchange) {
                if (!"GET".equals(exchange.getRequestMethod())
                        || !"isolated-review-reader".equals(exchange.getRequestHeaders().getFirst("X-Internal-API-Key"))) {
                    exchange.sendResponseHeaders(401, -1);
                    return;
                }
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, intent.length);
                exchange.getResponseBody().write(intent);
            }
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            var client = new PaymentReviewIntentClient(RestClient.builder(), url, "isolated-review-reader");
            assertDoesNotThrow(() -> client.requireCommittedIntent(order, payment, proof, buyer, tenant));
            assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                    () -> client.requireCommittedIntent(order, payment, UUID.randomUUID(), buyer, tenant))
                    .getStatusCode());

            var unavailable = new PaymentReviewIntentClient(RestClient.builder(), url, "");
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(ResponseStatusException.class,
                    () -> unavailable.requireCommittedIntent(order, payment, proof, buyer, tenant))
                    .getStatusCode());
        } finally {
            server.stop(0);
        }
    }
}
