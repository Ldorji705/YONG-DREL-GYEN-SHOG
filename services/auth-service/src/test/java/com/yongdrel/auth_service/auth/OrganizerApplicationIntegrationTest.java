package com.yongdrel.authservice.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.SignedJWT;
import com.yongdrel.authservice.AuthServiceApplication;
import com.yongdrel.authservice.user.AuthUser;
import com.yongdrel.authservice.user.AuthUserRepository;
import com.yongdrel.authservice.user.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest(classes = AuthServiceApplication.class, properties = {
        "spring.profiles.active=test",
        "spring.datasource.hikari.maximum-pool-size=2",
        "app.jwt.private-key=file:../../infrastructure/keys/private.pem",
        "app.jwt.public-key=file:../../infrastructure/keys/public.pem",
        "app.organizer.outbox.enabled=false"
})
class OrganizerApplicationIntegrationTest {
    private static final String REQUESTS = "/api/admin/organizer-requests";

    @Container
    @ServiceConnection
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4")
            .withCommand("--innodb-buffer-pool-size=48M", "--performance-schema=OFF")
            .withCreateContainerCmdModifier(cmd -> cmd.getHostConfig().withMemory(268435456L));

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired AuthUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;

    private final String email = "organizer-" + UUID.randomUUID() + "@example.test";
    private final String password = UUID.randomUUID().toString();
    private final String adminEmail = "admin-" + UUID.randomUUID() + "@example.test";
    private final String adminPassword = UUID.randomUUID().toString();

    @BeforeEach
    void setUp() {
        new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/manual/V3__create_organizer_applications.sql"
        )).execute(jdbc.getDataSource());
        AuthUser admin = new AuthUser();
        admin.setEmail(adminEmail);
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setRole(UserRole.ADMIN);
        users.saveAndFlush(admin);
    }

    @Test
    void adminCanReviewRequestsButApplicantCannot() throws Exception {
        apply();
        mvc.perform(post("/api/auth/organizer-applications")
                        .contentType(APPLICATION_JSON).content(application()))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/auth/organizer-login")
                        .contentType(APPLICATION_JSON).content(credentials(email, password)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());

        String userToken = loginToken(email, password);
        mvc.perform(get(REQUESTS).header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
        mvc.perform(get(REQUESTS)).andExpect(status().isUnauthorized());

        String adminToken = loginToken(adminEmail, adminPassword);
        String id = requestId(adminToken);
        mvc.perform(get(REQUESTS).param("status", "PENDING")
                        .param("email", email).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].email").value(email))
                .andExpect(jsonPath("$.items[0].requestedAt").exists());
        mvc.perform(post(REQUESTS + "/" + id + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        mvc.perform(post(REQUESTS + "/" + id + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM organizer_application_audit WHERE application_id = UUID_TO_BIN(?)",
                Integer.class, id));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM organizer_approval_outbox "
                        + "WHERE JSON_UNQUOTE(JSON_EXTRACT(payload, '$.applicationId')) = ?",
                Integer.class, id));
        assertEquals("ORGANIZER", loginRole("/api/auth/organizer-login", email, password));
    }

    @Test
    void rejectionRecordsReasonAndCannotBeApproved() throws Exception {
        apply();
        String adminToken = loginToken(adminEmail, adminPassword);
        String id = requestId(adminToken);

        mvc.perform(post(REQUESTS + "/" + id + "/reject")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("reason", "Please provide event details"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Please provide event details"));
        mvc.perform(post(REQUESTS + "/" + id + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());
        assertEquals("USER", loginRole("/api/auth/login", email, password));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM organizer_application_audit WHERE application_id = UUID_TO_BIN(?) "
                        + "AND decision = 'REJECTED' AND rejection_reason = ?",
                Integer.class, id, "Please provide event details"));
    }

    @Test
    void studentRegistrationAndLoginRemainAvailable() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(APPLICATION_JSON)
                        .content(credentials(email, password)))
                .andExpect(status().isCreated());
        assertEquals("USER", loginRole("/api/auth/login", email, password));
        mvc.perform(post("/api/auth/organizer-login").contentType(APPLICATION_JSON)
                        .content(credentials(email, password)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value("INELIGIBLE"));

        // Sliding session: a valid token is exchanged for a fresh one with the same user and role.
        String token = loginToken(email, password);
        String body = mvc.perform(post("/api/auth/refresh").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var refreshed = SignedJWT.parse(json.readTree(body).get("accessToken").asText()).getJWTClaimsSet();
        var original = SignedJWT.parse(token).getJWTClaimsSet();
        assertEquals(original.getSubject(), refreshed.getSubject());
        assertEquals("USER", refreshed.getStringClaim("role"));
        mvc.perform(post("/api/auth/refresh")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
    }

    private void apply() throws Exception {
        mvc.perform(post("/api/auth/organizer-applications")
                        .contentType(APPLICATION_JSON).content(application()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    private String application() throws Exception {
        return json.writeValueAsString(Map.of(
                "email", email,
                "password", password,
                "fullName", "Test Organizer",
                "organizationName", "Test Organization",
                "organizationType", "Club",
                "contactNumber", "00000000",
                "terms", true
        ));
    }

    private String credentials(String address, String secret) throws Exception {
        return json.writeValueAsString(Map.of("email", address, "password", secret));
    }

    private String loginToken(String address, String secret) throws Exception {
        String body = mvc.perform(post("/api/auth/login")
                        .contentType(APPLICATION_JSON).content(credentials(address, secret)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("accessToken").asText();
    }

    private String requestId(String adminToken) throws Exception {
        String body = mvc.perform(get(REQUESTS).param("status", "PENDING")
                        .param("email", email).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("items").get(0).get("id").asText();
    }

    private String loginRole(String path, String address, String secret) throws Exception {
        String token = loginToken(address, secret);
        return SignedJWT.parse(token).getJWTClaimsSet().getStringClaim("role");
    }
}
