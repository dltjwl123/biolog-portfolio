package com.biolog.biologserver.auth.common.service;

import com.biolog.biologserver.auth.common.config.AuthProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class JwtSessionRequirementTests {
    private static final String TEST_SECRET = "synthetic-unit-test-signing-secret";
    private final ObjectMapper mapper = new ObjectMapper();
    private final JwtService jwt = new JwtService(mapper, new AuthProperties(TEST_SECRET));

    @Test void signedAndUnexpiredAccessTokenMustContainAValidSessionId() throws Exception {
        Map<String, Object> payload = new HashMap<>(Map.of("sub", "1", "purpose", "access", "cv", 0,
                "exp", Instant.now().plusSeconds(900).getEpochSecond()));
        assertTrue(jwt.getAccessTokenPrincipal(sign(payload)).isEmpty());
        payload.put("sid", "invalid-session-id");
        assertTrue(jwt.getAccessTokenPrincipal(sign(payload)).isEmpty());
        UUID sessionId = UUID.randomUUID();
        payload.put("sid", sessionId.toString());
        assertEquals(sessionId, jwt.getAccessTokenPrincipal(sign(payload)).orElseThrow().sessionId());
    }

    private String sign(Map<String, Object> payload) throws Exception {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        String unsigned = encoder.encodeToString(mapper.writeValueAsBytes(Map.of("alg", "HS256", "typ", "JWT")))
                + "." + encoder.encodeToString(mapper.writeValueAsBytes(payload));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(TEST_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return unsigned + "." + encoder.encodeToString(mac.doFinal(unsigned.getBytes(StandardCharsets.UTF_8)));
    }
}
