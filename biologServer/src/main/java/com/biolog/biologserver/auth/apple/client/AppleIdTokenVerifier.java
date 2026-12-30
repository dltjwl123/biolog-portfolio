package com.biolog.biologserver.auth.apple.client;

import com.biolog.biologserver.auth.apple.config.AppleAuthProperties;
import com.biolog.biologserver.auth.apple.domain.AppleIdentity;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;

@Service
public class AppleIdTokenVerifier implements AppleTokenVerifier {

    private static final String APPLE_JWK_SET_URI = "https://appleid.apple.com/auth/keys";
    private static final Set<String> APPLE_ISSUERS = Set.of(
            "https://appleid.apple.com"
    );

    private final AppleAuthProperties properties;
    private final NimbusJwtDecoder jwtDecoder;

    @Autowired
    public AppleIdTokenVerifier(AppleAuthProperties properties) {
        this(properties, NimbusJwtDecoder.withJwkSetUri(APPLE_JWK_SET_URI).build());
    }

    AppleIdTokenVerifier(AppleAuthProperties properties, NimbusJwtDecoder jwtDecoder) {
        this.properties = properties;
        this.jwtDecoder = jwtDecoder;

        OAuth2TokenValidator<Jwt> issuerValidator = jwt -> jwt.getIssuer() != null
                && APPLE_ISSUERS.contains(jwt.getIssuer().toString())
                ? OAuth2TokenValidatorResult.success()
                : failure("Apple ID 토큰의 발급자가 올바르지 않습니다.");
        OAuth2TokenValidator<Jwt> audienceValidator = jwt -> jwt.getAudience().contains(properties.bundleId())
                ? OAuth2TokenValidatorResult.success()
                : failure("Apple ID 토큰의 대상이 올바르지 않습니다.");

        this.jwtDecoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(),
                issuerValidator,
                audienceValidator
        ));
    }

    @Override
    public AppleIdentity verify(String idToken, String nonce) {
        if (properties.bundleId() == null || properties.bundleId().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Apple 로그인 서버 설정이 완료되지 않았습니다."
            );
        }

        try {
            Jwt jwt = jwtDecoder.decode(idToken);
            String subject = jwt.getSubject();
            if (subject == null || subject.isBlank() || jwt.getExpiresAt() == null
                    || nonce == null || !nonce.equals(jwt.getClaimAsString("nonce"))) {
                throw unauthorized();
            }
            return new AppleIdentity(subject);
        } catch (JwtException exception) {
            throw unauthorized();
        }
    }

    private OAuth2TokenValidatorResult failure(String description) {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", description, null));
    }

    private ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "유효하지 않거나 만료된 Apple 토큰입니다.");
    }
}
