package com.yongdrel.ticket_inventory_service.config;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtDecoderConfigTest {
    private static final String ISSUER = "test-auth";
    private static final String AUDIENCE = "test-api";
    private static final String BUYER = UUID.randomUUID().toString();
    private static KeyPair trusted;
    private static KeyPair untrusted;
    private static JwtDecoder decoder;

    @BeforeAll
    static void setUp() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        trusted = generator.generateKeyPair();
        untrusted = generator.generateKeyPair();
        decoder = JwtDecoderConfig.decoder((RSAPublicKey) trusted.getPublic(), ISSUER, AUDIENCE);
    }

    @Test
    void acceptsBuyerWithoutTenantClaim() throws Exception {
        var jwt = decoder.decode(sign(claims().build(), trusted));
        assertEquals(BUYER, jwt.getSubject());
        assertNull(jwt.getClaimAsString("tenant_id"));
    }

    @Test
    void rejectsUntrustedSignatureIssuerAndAudience() {
        assertRejected(claims().build(), untrusted);
        assertRejected(claims().issuer("other-issuer").build(), trusted);
        assertRejected(claims().audience("other-audience").build(), trusted);
    }

    @Test
    void rejectsMissingExpirationExpiredTokensAndInvalidSubjects() {
        assertRejected(claims().expirationTime(null).build(), trusted);
        assertRejected(claims().expirationTime(Date.from(Instant.now().minusSeconds(300))).build(), trusted);
        assertRejected(claims().subject(null).build(), trusted);
        assertRejected(claims().subject("1-1-1-1-1").build(), trusted);
    }

    private static JWTClaimsSet.Builder claims() {
        return new JWTClaimsSet.Builder().issuer(ISSUER).audience(AUDIENCE).subject(BUYER)
                .expirationTime(Date.from(Instant.now().plusSeconds(300))).claim("role", "USER");
    }

    private static void assertRejected(JWTClaimsSet claims, KeyPair signer) {
        assertThrows(JwtException.class, () -> decoder.decode(sign(claims, signer)));
    }

    private static String sign(JWTClaimsSet claims, KeyPair signer) throws JOSEException {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        jwt.sign(new RSASSASigner(signer.getPrivate()));
        return jwt.serialize();
    }
}
