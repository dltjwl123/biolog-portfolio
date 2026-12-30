package com.biolog.biologserver.auth.apple.client;

import com.biolog.biologserver.auth.apple.config.AppleAuthProperties;
import com.biolog.biologserver.auth.apple.config.AppleTokenProperties;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import static org.junit.jupiter.api.Assertions.*;

class AppleClientSecretTests {
    @TempDir Path directory;

    @Test
    void signsShortLivedClientSecretWithRequiredClaims() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        var key = generator.generateKeyPair();
        Path path = directory.resolve("synthetic.p8");
        Files.writeString(path, "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(key.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n");
        AppleClientSecret secret = new AppleClientSecret(new AppleAuthProperties("org.example.biologdemo", 600),
                new AppleTokenProperties("test-team", "test-kid", path.toString(), ""));
        SignedJWT jwt = SignedJWT.parse(secret.create());
        assertTrue(jwt.verify(new ECDSAVerifier((ECPublicKey) key.getPublic())));
        assertEquals(JWSAlgorithm.ES256, jwt.getHeader().getAlgorithm());
        assertEquals("test-kid", jwt.getHeader().getKeyID());
        var claims = jwt.getJWTClaimsSet();
        assertEquals("test-team", claims.getIssuer());
        assertEquals("org.example.biologdemo", claims.getSubject());
        assertEquals(java.util.List.of("https://appleid.apple.com"), claims.getAudience());
        assertEquals(300_000, claims.getExpirationTime().getTime() - claims.getIssueTime().getTime());
    }

    @Test
    void missingConfigurationHasSafeError() {
        var secret = new AppleClientSecret(new AppleAuthProperties("org.example.biologdemo", 600),
                new AppleTokenProperties("", "", "", ""));
        ResponseStatusException error = assertThrows(ResponseStatusException.class, secret::create);
        assertEquals(503, error.getStatusCode().value());
        assertNull(error.getCause());
    }
}
