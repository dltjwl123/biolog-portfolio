package com.biolog.biologserver.identification.service;

import com.biolog.biologserver.auth.common.config.AuthProperties;
import com.biolog.biologserver.identification.dto.PendingIdentification;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

@Service
public class IdentificationSaveTokenService {
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final ObjectMapper objectMapper;
    private final AuthProperties authProperties;

    public IdentificationSaveTokenService(ObjectMapper objectMapper, AuthProperties authProperties) {
        this.objectMapper = objectMapper;
        this.authProperties = authProperties;
    }

    public String create(PendingIdentification identification, long expirationSeconds) {
        try {
            String payload = ENCODER.encodeToString(objectMapper.writeValueAsBytes(Map.of(
                    "purpose", "identification-save",
                    "exp", Instant.now().plusSeconds(expirationSeconds).getEpochSecond(),
                    "identification", identification
            )));
            return payload + "." + sign(payload);
        } catch (Exception exception) {
            throw new IllegalStateException("동정 저장 토큰을 생성할 수 없습니다.", exception);
        }
    }

    public PendingIdentification verify(String token, Integer expectedUserId) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 2 || !constantTimeEquals(sign(parts[0]), parts[1])) {
                throw invalidToken();
            }
            Map<?, ?> payload = objectMapper.readValue(DECODER.decode(parts[0]), Map.class);
            Object expiresAt = payload.get("exp");
            if (!"identification-save".equals(payload.get("purpose"))
                    || !(expiresAt instanceof Number expiry)
                    || expiry.longValue() <= Instant.now().getEpochSecond()) {
                throw invalidToken();
            }
            PendingIdentification identification = objectMapper.convertValue(
                    payload.get("identification"), PendingIdentification.class
            );
            if (!expectedUserId.equals(identification.userId())) {
                throw invalidToken();
            }
            return identification;
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (Exception exception) {
            throw invalidToken();
        }
    }

    private String sign(String value) throws Exception {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        mac.init(new SecretKeySpec(authProperties.jwtSecret().getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
        return ENCODER.encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }

    private boolean constantTimeEquals(String first, String second) {
        return java.security.MessageDigest.isEqual(
                first.getBytes(StandardCharsets.UTF_8), second.getBytes(StandardCharsets.UTF_8)
        );
    }

    private ResponseStatusException invalidToken() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "동정 결과가 만료되었거나 유효하지 않습니다.");
    }
}
