package com.yongdrel.ticket_inventory_service.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.io.IOException;
import java.security.interfaces.RSAPublicKey;
import java.util.UUID;

@Configuration
public class JwtDecoderConfig {
    @Bean
    JwtDecoder jwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.public-key-location}") Resource publicKeyResource,
            @Value("${app.jwt.issuer:yongdrel-auth}") String issuer,
            @Value("${app.jwt.audience:yongdrel-api}") String audience) throws IOException {
        try (var input = publicKeyResource.getInputStream()) {
            return decoder(RsaKeyConverters.x509().convert(input), issuer, audience);
        }
    }

    static JwtDecoder decoder(RSAPublicKey publicKey, String issuer, String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(publicKey).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer),
                jwt -> jwt.getAudience() != null && jwt.getAudience().contains(audience)
                        ? OAuth2TokenValidatorResult.success() : invalid("Invalid JWT audience"),
                jwt -> jwt.getExpiresAt() != null
                        ? OAuth2TokenValidatorResult.success() : invalid("Missing JWT expiration"),
                JwtDecoderConfig::validateSubject));
        return decoder;
    }

    private static OAuth2TokenValidatorResult validateSubject(Jwt jwt) {
        String subject = jwt.getSubject();
        if (subject != null) {
            try {
                if (UUID.fromString(subject).toString().equalsIgnoreCase(subject)) {
                    return OAuth2TokenValidatorResult.success();
                }
            } catch (IllegalArgumentException ignored) {
                // Invalid UUID syntax.
            }
        }
        return invalid("JWT subject must be a UUID");
    }

    private static OAuth2TokenValidatorResult invalid(String description) {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", description, null));
    }
}
