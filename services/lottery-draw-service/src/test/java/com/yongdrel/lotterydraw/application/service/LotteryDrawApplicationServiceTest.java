package com.yongdrel.lotterydraw.application.service;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.yongdrel.lotterydraw.adapter.out.persistence.DrawRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.mysql.MySQLContainer;
import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "RUN_DRAW_MYSQL_TESTS", matches = "true")
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.internal.ticket-api-key=isolated-ticket",
        "app.internal.order-api-key=isolated-order",
        "app.internal.draw-winner-api-key=isolated-winner",
        "spring.rabbitmq.host=127.0.0.1", "spring.rabbitmq.port=1"
})
class LotteryDrawApplicationServiceTest {
    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
            .withTmpFs(Map.of("/var/lib/mysql", "rw"));
    private static final ObjectMapper JSON = new ObjectMapper();
    private static HttpServer server;
    private static Fixture fixture;
    @TempDir static Path temp;

    @Autowired LotteryDrawApplicationService service;
    @Autowired DrawRepository draws;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String publicKey = Base64.getMimeEncoder(64, new byte[]{'\n'})
                .encodeToString(generator.generateKeyPair().getPublic().getEncoded());
        Path pem = temp.resolve("public.pem");
        Files.writeString(pem, "-----BEGIN PUBLIC KEY-----\n" + publicKey + "\n-----END PUBLIC KEY-----\n");
        MYSQL.start();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", LotteryDrawApplicationServiceTest::reply);
        server.start();
        for (String upstream : List.of("event", "ticket", "order", "prize", "winner")) {
            registry.add("app.services." + upstream + "-url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
        }
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.security.oauth2.resourceserver.jwt.public-key-location", () -> pem.toUri().toString());
    }

    @BeforeEach
    void fixtures() {
        fixture = new Fixture();
    }

    @AfterAll
    static void stop() {
        if (server != null) server.stop(0);
        MYSQL.stop();
    }

    @Test
    void onlyConfirmedIssuedTicketParticipatesAndPublicationRetryDoesNotRedraw() {
        fixture.publishStatus.set(503);
        assertStatus(HttpStatus.SERVICE_UNAVAILABLE, this::draw);
        var persisted = draws.findByEventId(fixture.event).orElseThrow();
        assertEquals(fixture.eligible.toString(), persisted.getTicketSnapshot());
        assertEquals(1, persisted.getEligibleTicketCount());
        assertEquals(fixture.eligible, persisted.getWinners().get(0).getTicketId());
        assertEquals(fixture.prize, persisted.getWinners().get(0).getPrizeId());
        assertEquals(fixture.buyer, persisted.getWinners().get(0).getUserId());
        byte[] first = fixture.published;

        fixture.publishStatus.set(204);
        var replay = draw();
        assertEquals(persisted.getId(), replay.getId());
        assertEquals(persisted.getRevealedSeed(), replay.getRevealedSeed());
        assertArrayEquals(first, fixture.published);
        var request = JSON.readTree(first);
        assertEquals(fixture.event.toString(), request.get("eventId").asText());
        assertEquals(fixture.buyer.toString(), request.get("winners").get(0).get("userId").asText());
        assertEquals(1, request.get("winners").get(0).get("prizeTier").asInt());
        assertEquals(1, fixture.candidateReads.get(), "Retry must reuse the stored candidate snapshot");
        assertStatus(HttpStatus.CONFLICT, () -> service.executeDraw(fixture.event, 1,
                List.of(UUID.randomUUID()), fixture.owner.toString(), "isolated-organizer"));
    }

    @Test
    void blocksEarlyAndCrossOwnerDrawBeforeReadingTickets() {
        fixture.endDate = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(30);
        assertStatus(HttpStatus.CONFLICT, this::draw);
        fixture.endDate = LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1);
        assertStatus(HttpStatus.FORBIDDEN, () -> service.executeDraw(fixture.event, 1, List.of(fixture.prize),
                UUID.randomUUID().toString(), "isolated-organizer"));
        assertEquals(0, fixture.candidateReads.get());
        assertTrue(draws.findByEventId(fixture.event).isEmpty());
    }

    @Test
    void unpaidRecordsCannotFillAShortfall() {
        assertStatus(HttpStatus.CONFLICT, () -> service.executeDraw(fixture.event, 2,
                List.of(fixture.prize, fixture.prize), fixture.owner.toString(), "isolated-organizer"));
        assertTrue(draws.findByEventId(fixture.event).isEmpty());
        assertNull(fixture.published);
    }

    private com.yongdrel.lotterydraw.adapter.out.persistence.DrawEntity draw() {
        return service.executeDraw(fixture.event, 1, List.of(fixture.prize),
                fixture.owner.toString(), "isolated-organizer");
    }

    private static void reply(HttpExchange exchange) throws java.io.IOException {
        try (exchange) {
            var f = fixture;
            String path = exchange.getRequestURI().getPath();
            String key = exchange.getRequestHeaders().getFirst("X-Internal-API-Key");
            if (path.equals("/api/events/" + f.event)) {
                if (!bearer(exchange)) { send(exchange, 401, null); return; }
                send(exchange, 200, Map.of("id", f.event, "createdBy", f.owner, "status", "COMPLETED",
                        "endDate", f.endDate.toString()));
            } else if (path.equals("/internal/tickets/draw-candidates")) {
                if (!"isolated-ticket".equals(key)) { send(exchange, 401, null); return; }
                f.candidateReads.incrementAndGet();
                send(exchange, 200, List.of(candidate(f, f.eligible, f.paidOrder),
                        candidate(f, f.unpaid, f.unpaidOrder)));
            } else if (path.equals("/internal/orders/" + f.paidOrder + "/payment-details")
                    || path.equals("/internal/orders/" + f.unpaidOrder + "/payment-details")) {
                if (!"isolated-order".equals(key)) { send(exchange, 401, null); return; }
                boolean paid = path.contains(f.paidOrder.toString());
                send(exchange, 200, Map.of("orderId", paid ? f.paidOrder : f.unpaidOrder, "eventId", f.event,
                        "userId", f.buyer, "quantity", 1, "status", paid ? "CONFIRMED" : "AWAITING_PAYMENT"));
            } else if (path.equals("/api/prizes/" + f.prize)) {
                if (!bearer(exchange)) { send(exchange, 401, null); return; }
                send(exchange, 200, Map.of("id", f.prize, "createdBy", f.owner, "quantity", 1, "status", "AVAILABLE"));
            } else if (path.equals("/internal/winners/draw-results")) {
                if (!"isolated-winner".equals(key)) { send(exchange, 401, null); return; }
                f.published = exchange.getRequestBody().readAllBytes();
                send(exchange, f.publishStatus.get(), null);
            } else if (path.equals("/internal/tickets/draw-metadata")) {
                if (!"isolated-ticket".equals(key)) { send(exchange, 401, null); return; }
                send(exchange, 204, null);
            } else {
                send(exchange, 404, null);
            }
        }
    }

    private static boolean bearer(HttpExchange exchange) {
        return "Bearer isolated-organizer".equals(exchange.getRequestHeaders().getFirst("Authorization"));
    }

    private static Map<String, Object> candidate(Fixture f, UUID ticket, UUID order) {
        return Map.of("ticketId", ticket, "orderId", order, "eventId", f.event,
                "userId", f.buyer, "ticketIndex", 1);
    }

    private static void send(HttpExchange exchange, int status, Object body) throws java.io.IOException {
        if (body == null) {
            exchange.sendResponseHeaders(status, -1);
        } else {
            byte[] encoded = JSON.writeValueAsString(body).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, encoded.length);
            exchange.getResponseBody().write(encoded);
        }
    }

    private static void assertStatus(HttpStatus expected, Runnable action) {
        assertEquals(expected, assertThrows(ResponseStatusException.class, action::run).getStatusCode());
    }

    private static final class Fixture {
        final UUID event = UUID.randomUUID();
        final UUID owner = UUID.randomUUID();
        final UUID buyer = UUID.randomUUID();
        final UUID prize = UUID.randomUUID();
        final UUID eligible = UUID.randomUUID();
        final UUID unpaid = UUID.randomUUID();
        final UUID paidOrder = UUID.randomUUID();
        final UUID unpaidOrder = UUID.randomUUID();
        final AtomicInteger publishStatus = new AtomicInteger(204);
        final AtomicInteger candidateReads = new AtomicInteger();
        volatile LocalDateTime endDate = LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1);
        volatile byte[] published;
    }
}
