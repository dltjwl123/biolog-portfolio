package com.biolog.biologserver.auth.apple.client;

import com.biolog.biologserver.auth.apple.config.AppleAuthProperties;
import com.biolog.biologserver.auth.apple.config.AppleTokenProperties;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

@Component
public class AppleClientSecret {
    private final AppleAuthProperties auth;
    private final AppleTokenProperties tokens;

    public AppleClientSecret(AppleAuthProperties auth, AppleTokenProperties tokens) {
        this.auth = auth;
        this.tokens = tokens;
    }

    public String create() {
        try {
            if (tokens.teamId() == null || tokens.teamId().isBlank()
                    || tokens.keyId() == null || tokens.keyId().isBlank()
                    || tokens.privateKeyPath() == null || tokens.privateKeyPath().isBlank()) {
                throw new IllegalStateException();
            }
            String pem = Files.readString(Path.of(tokens.privateKeyPath()));
            byte[] encoded = Base64.getDecoder().decode(pem
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", ""));
            ECPrivateKey key = (ECPrivateKey) KeyFactory.getInstance("EC")
                    .generatePrivate(new PKCS8EncodedKeySpec(encoded));
            Instant now = Instant.now();
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256)
                    .keyID(tokens.keyId()).build(), new JWTClaimsSet.Builder()
                    .issuer(tokens.teamId()).subject(auth.bundleId())
                    .audience("https://appleid.apple.com")
                    .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(300))).build());
            jwt.sign(new ECDSASigner(key));
            return jwt.serialize();
        } catch (Exception exception) {
            // Do not attach causes: key paths, PEM contents or Apple tokens must not reach logs.
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Apple 로그인 서버 설정을 확인해주세요.");
        }
    }
}
