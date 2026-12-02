package com.yongdrel.apigateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "JWT_PUBLIC_KEY_PATH=../infrastructure/keys/public.pem",
                "spring.cloud.config.enabled=false",
                "spring.config.import="
        }
)
@AutoConfigureWebTestClient
class GatewaySecurityTest {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void protectedEndpoint_shouldRejectRequestWithoutJwt() {
        webTestClient.get()
                .uri("/api/users")
                .exchange()
                .expectStatus()
                .isUnauthorized();
    }

    @Test
    void organizerReviewRoute_rejectsAuthenticatedNonAdmin() {
        webTestClient.mutateWith(mockJwt()
                        .jwt(jwt -> jwt.claim("role", "USER"))
                        .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                .get()
                .uri("/api/admin/organizer-requests")
                .exchange()
                .expectStatus()
                .isForbidden();
    }
}
