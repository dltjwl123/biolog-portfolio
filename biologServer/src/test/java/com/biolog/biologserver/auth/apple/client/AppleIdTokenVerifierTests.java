package com.biolog.biologserver.auth.apple.client;

import com.biolog.biologserver.auth.apple.config.AppleAuthProperties;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AppleIdTokenVerifierTests {
    private RSAKey key;
    private AppleIdTokenVerifier verifier;

    @BeforeEach
    void setUp() throws Exception {
        key = new RSAKeyGenerator(2048).generate();
        verifier = new AppleIdTokenVerifier(new AppleAuthProperties("org.example.biologdemo", 600),
                NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build());
    }

    @Test
    void verifiesSignedAppleIdentity() throws Exception {
        assertEquals("apple-user", verifier.verify(token("https://appleid.apple.com", "org.example.biologdemo",
                Instant.now().plusSeconds(300), "request-nonce", key), "request-nonce").subject());
    }

    @Test
    void rejectsWrongIssuerAudienceNonceAndExpiration() throws Exception {
        assertRejected("https://example.com", "org.example.biologdemo", Instant.now().plusSeconds(300), "request-nonce");
        assertRejected("https://appleid.apple.com", "another.app", Instant.now().plusSeconds(300), "request-nonce");
        assertRejected("https://appleid.apple.com", "org.example.biologdemo", Instant.now().minusSeconds(120), "request-nonce");
        assertRejected("https://appleid.apple.com", "org.example.biologdemo", Instant.now().plusSeconds(300), "wrong-nonce");
        assertRejected("https://appleid.apple.com", "org.example.biologdemo", null, "request-nonce");
    }

    @Test
    void rejectsAnotherSigningKeyAndMalformedToken() throws Exception {
        String forged = token("https://appleid.apple.com", "org.example.biologdemo", Instant.now().plusSeconds(300),
                "request-nonce", new RSAKeyGenerator(2048).generate());
        assertThrows(ResponseStatusException.class, () -> verifier.verify(forged, "request-nonce"));
        assertThrows(ResponseStatusException.class, () -> verifier.verify("invalid", "request-nonce"));
    }

    private void assertRejected(String issuer, String audience, Instant expiration, String nonce) throws Exception {
        String value = token(issuer, audience, expiration, nonce, key);
        assertThrows(ResponseStatusException.class, () -> verifier.verify(value, "request-nonce"));
    }

    private String token(String issuer, String audience, Instant expiration, String nonce, RSAKey signingKey)
            throws Exception {
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder().subject("apple-user")
                .issuer(issuer).audience(audience).issueTime(Date.from(Instant.now())).claim("nonce", nonce);
        if (expiration != null) {
            claims.expirationTime(Date.from(expiration));
        }
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims.build());
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }
}
