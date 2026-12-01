package com.yongdrel.authservice.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.SignedJWT;
import com.yongdrel.authservice.AuthServiceApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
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
        "app.organizer.provisioning.enabled=true",
        "app.organizer.provisioning.key=isolated-test-review"
})
class OrganizerApplicationIntegrationTest {
    @Container @ServiceConnection
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4")
            .withCommand("--innodb-buffer-pool-size=48M", "--performance-schema=OFF")
            .withCreateContainerCmdModifier(cmd -> cmd.getHostConfig().withMemory(268435456L));

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    private final String email = "organizer-" + UUID.randomUUID() + "@example.test";
    private final String password = UUID.randomUUID().toString();

    @BeforeEach
    void migrate() {
        new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/manual/V3__create_organizer_applications.sql")).execute(jdbc.getDataSource());
    }

    @Test
    void pendingRoleCannotEscalateAndApprovalEnablesOrganizerLogin() throws Exception {
        apply();
        mvc.perform(post("/api/auth/organizer-applications").contentType(APPLICATION_JSON).content(application()))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/auth/organizer-login").contentType(APPLICATION_JSON).content(credentials()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
        assertEquals("USER", loginRole("/api/auth/login"));
        mvc.perform(get("/internal/admin/organizers/applications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/admin/organizers/applications").header("X-Admin-Provisioning-Key", "isolated-test-review"))
                .andExpect(status().isOk());
        mvc.perform(post("/internal/admin/organizers").header("X-Admin-Provisioning-Key", "isolated-test-review")
                        .contentType(APPLICATION_JSON).content(json.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isConflict());

        decide(true, "wrong-key", 401);
        decide(true, "isolated-test-review", 204);
        decide(true, "isolated-test-review", 204);
        decide(false, "isolated-test-review", 409);
        assertEquals("ORGANIZER", loginRole("/api/auth/organizer-login"));
    }

    @Test
    void rejectionPreservesUserRole() throws Exception {
        apply();
        decide(false, "isolated-test-review", 204);
        decide(true, "isolated-test-review", 409);
        mvc.perform(post("/api/auth/organizer-login").contentType(APPLICATION_JSON).content(credentials()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value("REJECTED"));
        assertEquals("USER", loginRole("/api/auth/login"));
    }

    @Test
    void studentRegistrationAndLoginRemainAvailable() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(APPLICATION_JSON).content(credentials()))
                .andExpect(status().isCreated());
        assertEquals("USER", loginRole("/api/auth/login"));
        mvc.perform(post("/api/auth/organizer-login").contentType(APPLICATION_JSON).content(credentials()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value("INELIGIBLE"));
    }

    private String credentials() throws Exception {
        return json.writeValueAsString(Map.of("email", email, "password", password));
    }

    private String application() throws Exception {
        return json.writeValueAsString(Map.of("email", email, "password", password, "fullName", "Test Organizer",
                "organizationName", "Test Organization", "organizationType", "Club", "contactNumber", "00000000",
                "terms", true));
    }

    private void apply() throws Exception {
        mvc.perform(post("/api/auth/organizer-applications").contentType(APPLICATION_JSON).content(application()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING"));
    }

    private void decide(boolean approved, String key, int expected) throws Exception {
        mvc.perform(post("/internal/admin/organizers/applications/decision").header("X-Admin-Provisioning-Key", key)
                        .contentType(APPLICATION_JSON).content(json.writeValueAsString(Map.of("email", email, "approved", approved))))
                .andExpect(status().is(expected));
    }

    private String loginRole(String path) throws Exception {
        String response = mvc.perform(post(path).contentType(APPLICATION_JSON).content(credentials()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return SignedJWT.parse(json.readTree(response).get("accessToken").asText()).getJWTClaimsSet().getStringClaim("role");
    }
}
