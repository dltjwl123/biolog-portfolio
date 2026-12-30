package com.biolog.biologserver.auth.common.service;

import com.biolog.biologserver.auth.common.config.AuthProperties;
import com.biolog.biologserver.user.domain.User;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

@Service
public class JwtService {

    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String ACCESS_TOKEN_PURPOSE = "access";
    private static final String APPLE_REGISTRATION_TOKEN_PURPOSE = "apple-registration";
    private static final String GOOGLE_REGISTRATION_TOKEN_PURPOSE = "google-registration";
    private static final String NAVER_REGISTRATION_TOKEN_PURPOSE = "naver-registration";
    private static final String KAKAO_REGISTRATION_TOKEN_PURPOSE = "kakao-registration";
    private static final String PASSWORD_RESET_TOKEN_PURPOSE = "password-reset";

    private final ObjectMapper objectMapper;
    private final AuthProperties properties;

    public JwtService(ObjectMapper objectMapper, AuthProperties properties) {
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public String createToken(User user, java.util.UUID sessionId, long expirationSeconds) {
        Instant now = Instant.now();
        Map<String, Object> payload = new HashMap<>();
        payload.put("sub", user.getId().toString());
        payload.put("purpose", ACCESS_TOKEN_PURPOSE);
        payload.put("cv", user.getCredentialVersion());
        payload.put("sid", java.util.Objects.requireNonNull(sessionId, "세션 ID가 필요합니다.").toString());
        payload.put("iat", now.getEpochSecond());
        payload.put("exp", now.plusSeconds(expirationSeconds).getEpochSecond());
        if (user.getEmail() != null) {
            payload.put("email", user.getEmail());
        }
        return createSignedToken(payload);
    }

    public String createGoogleRegistrationToken(String googleSubject, long expirationSeconds) {
        Instant now = Instant.now();
        return createSignedToken(Map.of(
                "sub", googleSubject,
                "purpose", GOOGLE_REGISTRATION_TOKEN_PURPOSE,
                "iat", now.getEpochSecond(),
                "exp", now.plusSeconds(expirationSeconds).getEpochSecond()
        ));
    }

    public String createAdminToken(java.util.UUID adminId, java.util.UUID sessionId, long seconds) {
        Instant now = Instant.now();
        return createSignedToken(Map.of("sub", adminId.toString(), "sid", sessionId.toString(),
                "purpose", "admin-access", "iat", now.getEpochSecond(), "exp", now.plusSeconds(seconds).getEpochSecond()));
    }

    public record AdminPrincipal(java.util.UUID adminId, java.util.UUID sessionId) {}

    public Optional<AdminPrincipal> getAdminPrincipal(String token) {
        try {
            return readPayload(token).filter(payload -> "admin-access".equals(payload.get("purpose")))
                    .map(payload -> new AdminPrincipal(java.util.UUID.fromString((String) payload.get("sub")),
                            java.util.UUID.fromString((String) payload.get("sid"))));
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }

    public Optional<String> getGoogleRegistrationSubject(String token) {
        return readPayload(token)
                .filter(payload -> GOOGLE_REGISTRATION_TOKEN_PURPOSE.equals(payload.get("purpose")))
                .map(payload -> payload.get("sub"))
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .filter(subject -> !subject.isBlank());
    }

    public String createAppleRegistrationToken(String appleSubject, long expirationSeconds) {
        Instant now = Instant.now();
        return createSignedToken(Map.of(
                "sub", appleSubject,
                "purpose", APPLE_REGISTRATION_TOKEN_PURPOSE,
                "iat", now.getEpochSecond(),
                "exp", now.plusSeconds(expirationSeconds).getEpochSecond()
        ));
    }

    public Optional<String> getAppleRegistrationSubject(String token) {
        return readPayload(token)
                .filter(payload -> APPLE_REGISTRATION_TOKEN_PURPOSE.equals(payload.get("purpose")))
                .map(payload -> payload.get("sub"))
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .filter(subject -> !subject.isBlank());
    }

    public String createNaverRegistrationToken(String naverSubject, long expirationSeconds) {
        Instant now = Instant.now();
        return createSignedToken(Map.of(
                "sub", naverSubject,
                "purpose", NAVER_REGISTRATION_TOKEN_PURPOSE,
                "iat", now.getEpochSecond(),
                "exp", now.plusSeconds(expirationSeconds).getEpochSecond()
        ));
    }

    public Optional<String> getNaverRegistrationSubject(String token) {
        return readPayload(token)
                .filter(payload -> NAVER_REGISTRATION_TOKEN_PURPOSE.equals(payload.get("purpose")))
                .map(payload -> payload.get("sub"))
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .filter(subject -> !subject.isBlank());
    }

    public String createKakaoRegistrationToken(String kakaoSubject, long expirationSeconds) {
        Instant now = Instant.now();
        return createSignedToken(Map.of(
                "sub", kakaoSubject,
                "purpose", KAKAO_REGISTRATION_TOKEN_PURPOSE,
                "iat", now.getEpochSecond(),
                "exp", now.plusSeconds(expirationSeconds).getEpochSecond()
        ));
    }

    public Optional<String> getKakaoRegistrationSubject(String token) {
        return readPayload(token)
                .filter(payload -> KAKAO_REGISTRATION_TOKEN_PURPOSE.equals(payload.get("purpose")))
                .map(payload -> payload.get("sub"))
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .filter(subject -> !subject.isBlank());
    }

    private String createSignedToken(Map<String, Object> payload) {
        String header = encodeJson(Map.of("alg", "HS256", "typ", "JWT"));
        String body = encodeJson(payload);
        String unsignedToken = header + "." + body;
        return unsignedToken + "." + sign(unsignedToken);
    }

    public Optional<Integer> getUserId(String token) {
        return getAccessTokenPrincipal(token).map(AccessTokenPrincipal::userId);
    }

    public Optional<AccessTokenPrincipal> getAccessTokenPrincipal(String token) {
        try {
            Optional<Map<?, ?>> optionalPayload = readPayload(token);
            if (optionalPayload.isEmpty()) {
                return Optional.empty();
            }
            Map<?, ?> payload = optionalPayload.get();
            Object subject = payload.get("sub");
            if (!ACCESS_TOKEN_PURPOSE.equals(payload.get("purpose")) || !(subject instanceof String userId)) {
                return Optional.empty();
            }
            if (!(payload.get("sid") instanceof String)) return Optional.empty();
            Object credentialVersion = payload.get("cv");
            int parsedCredentialVersion = credentialVersion instanceof Number version
                    ? version.intValue()
                    : 0;
            return Optional.of(new AccessTokenPrincipal(
                    Integer.parseInt(userId),
                    parsedCredentialVersion,
                    java.util.UUID.fromString((String) payload.get("sid"))
            ));
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    public String createPasswordResetToken(Integer requestId, long expirationSeconds) {
        Instant now = Instant.now();
        return createSignedToken(Map.of(
                "sub", requestId.toString(),
                "purpose", PASSWORD_RESET_TOKEN_PURPOSE,
                "iat", now.getEpochSecond(),
                "exp", now.plusSeconds(expirationSeconds).getEpochSecond()
        ));
    }

    public Optional<Integer> getPasswordResetRequestId(String token) {
        try {
            return readPayload(token)
                    .filter(payload -> PASSWORD_RESET_TOKEN_PURPOSE.equals(payload.get("purpose")))
                    .map(payload -> payload.get("sub"))
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .map(Integer::parseInt);
        } catch (NumberFormatException ignored) {
            return Optional.empty();
        }
    }

    public record AccessTokenPrincipal(Integer userId, int credentialVersion, java.util.UUID sessionId) {
    }

    private Optional<Map<?, ?>> readPayload(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3 || !constantTimeEquals(sign(parts[0] + "." + parts[1]), parts[2])) {
                return Optional.empty();
            }

            Map<?, ?> payload = objectMapper.readValue(URL_DECODER.decode(parts[1]), Map.class);
            Object expiresAt = payload.get("exp");
            if (!(expiresAt instanceof Number expiry)
                    || expiry.longValue() <= Instant.now().getEpochSecond()) {
                return Optional.empty();
            }
            return Optional.of(payload);
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    private String encodeJson(Map<String, Object> value) {
        try {
            return URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(value));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("JWT를 생성할 수 없습니다.", exception);
        }
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(properties.jwtSecret().getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return URL_ENCODER.encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("JWT 서명에 실패했습니다.", exception);
        }
    }

    private boolean constantTimeEquals(String first, String second) {
        return java.security.MessageDigest.isEqual(
                first.getBytes(StandardCharsets.UTF_8), second.getBytes(StandardCharsets.UTF_8)
        );
    }
}
