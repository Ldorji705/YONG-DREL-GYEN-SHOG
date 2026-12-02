package com.yongdrel.winner.application.service;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.yongdrel.winner.adapter.out.persistence.WinnerRepository;
import com.yongdrel.winner.application.service.DrawResultsService.Result;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.mysql.MySQLContainer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "RUN_WINNER_MYSQL_TESTS", matches = "true")
@SpringBootTest(properties = {
        "app.internal.draw-winner-api-key=isolated-draw",
        "app.services.event-url=http://127.0.0.1:1",
        "app.services.prize-url=http://127.0.0.1:1"
})
class DrawResultsIntegrationTest {
    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
            .withTmpFs(Map.of("/var/lib/mysql", "rw"));
    private static KeyPair signingKey;
    @TempDir static Path temp;

    @Autowired DrawResultsService service;
    @Autowired WinnerRepository winners;
    @Autowired WebApplicationContext web;
    @Autowired FilterChainProxy security;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        signingKey = generator.generateKeyPair();
        Path pem = temp.resolve("test-public.pem");
        String encoded = Base64.getMimeEncoder(64, new byte[]{'\n'})
                .encodeToString(signingKey.getPublic().getEncoded());
        Files.writeString(pem, "-----BEGIN PUBLIC KEY-----\n" + encoded + "\n-----END PUBLIC KEY-----\n");
        MYSQL.start();
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.security.oauth2.resourceserver.jwt.public-key-location", () -> pem.toUri().toString());
    }

    @AfterAll
    static void stop() {
        MYSQL.stop();
    }

    @Test
    void recordsOneWinnerPerDrawTicketAndStudentOnlySeesOwnResult() throws Exception {
        UUID draw = UUID.randomUUID(), event = UUID.randomUUID(), buyer = UUID.randomUUID(),
                ticket = UUID.randomUUID(), prize = UUID.randomUUID();
        String payload = """
                {"drawId":"%s","eventId":"%s","winners":[{"ticketId":"%s","userId":"%s","prizeId":"%s","prizeTier":1}]}
                """.formatted(draw, event, ticket, buyer, prize);
        var mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        String route = "/internal/winners/draw-results";
        mvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content(payload)
                        .header("X-Internal-API-Key", "invalid"))
                .andExpect(status().isUnauthorized());
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content(payload)
                            .header("X-Internal-API-Key", "isolated-draw"))
                    .andExpect(status().isNoContent());
        }
        mvc.perform(post(route).contentType(MediaType.APPLICATION_JSON)
                        .content(payload.replace(ticket.toString(), UUID.randomUUID().toString()))
                        .header("X-Internal-API-Key", "isolated-draw"))
                .andExpect(status().isConflict());
        assertEquals(1, winners.findByEventId(event).size());
        mvc.perform(get("/api/winners/published"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.drawId == '%s')].ticketId".formatted(draw)).value(
                        org.hamcrest.Matchers.contains(ticket.toString())))
                .andExpect(jsonPath("$[*].userId").isEmpty());
        mvc.perform(get("/api/winners/me").header("Authorization", "Bearer " + token(buyer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].ticketId").value(ticket.toString()))
                .andExpect(jsonPath("$[0].eventId").value(event.toString()))
                .andExpect(jsonPath("$[0].prizeId").value(prize.toString()))
                .andExpect(jsonPath("$[0].prizeTier").value(1))
                .andExpect(jsonPath("$[0].verifiedAt").isNotEmpty());
        mvc.perform(get("/api/winners/me").header("Authorization", "Bearer " + token(UUID.randomUUID())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void concurrentExactReplaysDoNotDuplicateWinner() throws Exception {
        UUID draw = UUID.randomUUID(), event = UUID.randomUUID();
        var results = List.of(new Result(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 1));
        var barrier = new CyclicBarrier(2);
        var threads = Executors.newFixedThreadPool(2);
        try {
            var a = threads.submit(() -> { barrier.await(6, TimeUnit.SECONDS); service.record(draw, event, results); return true; });
            var b = threads.submit(() -> { barrier.await(6, TimeUnit.SECONDS); service.record(draw, event, results); return true; });
            assertTrue(a.get(10, TimeUnit.SECONDS));
            assertTrue(b.get(10, TimeUnit.SECONDS));
        } finally {
            threads.shutdownNow();
        }
        assertEquals(1, winners.findByEventId(event).size());
    }

    @Test
    void winnerStaysHiddenUntilRevealTime() throws Exception {
        UUID draw = UUID.randomUUID(), event = UUID.randomUUID(), buyer = UUID.randomUUID(), ticket = UUID.randomUUID();
        service.record(draw, event, Instant.now().plusSeconds(300),
                List.of(new Result(ticket, buyer, UUID.randomUUID(), 1)));
        var mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        mvc.perform(get("/api/winners/me").header("Authorization", "Bearer " + token(buyer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/winners/published"))
                .andExpect(jsonPath("$[?(@.drawId == '%s')]".formatted(draw)).isEmpty());

        UUID revealedDraw = UUID.randomUUID();
        service.record(revealedDraw, UUID.randomUUID(), Instant.now().minusSeconds(1),
                List.of(new Result(UUID.randomUUID(), buyer, UUID.randomUUID(), 1)));
        mvc.perform(get("/api/winners/me").header("Authorization", "Bearer " + token(buyer)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].drawId").value(revealedDraw.toString()));
    }

    private static String token(UUID buyer) throws Exception {
        var claims = new JWTClaimsSet.Builder().issuer("yongdrel-auth").audience("yongdrel-api")
                .subject(buyer.toString()).claim("role", "USER")
                .expirationTime(Date.from(Instant.now().plusSeconds(300))).build();
        var token = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        token.sign(new RSASSASigner(signingKey.getPrivate()));
        return token.serialize();
    }
}
