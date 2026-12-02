package com.yongdrel.apigateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GatewayRoleConversionTest {
    @Test
    void mapsOnlySignedRoleClaimToRoleAuthority() {
        GatewaySecurityConfig config = new GatewaySecurityConfig();
        Jwt adminJwt = token("ADMIN");
        Jwt userJwt = token("USER");
        Jwt unknownJwt = token("OTHER");

        var admin = (JwtAuthenticationToken) config.convertJwt(adminJwt).block();
        var user = (JwtAuthenticationToken) config.convertJwt(userJwt).block();
        var unknown = (JwtAuthenticationToken) config.convertJwt(unknownJwt).block();

        assertTrue(admin.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
        assertTrue(user.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_USER")));
        assertTrue(unknown.getAuthorities().isEmpty());
    }

    private static Jwt token(String role) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("signed").header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .issuedAt(now).expiresAt(now.plusSeconds(60))
                .claim("role", role).build();
    }
}
