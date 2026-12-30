package com.biolog.biologserver.auth.google.client;

import com.biolog.biologserver.auth.google.config.GoogleAuthProperties;
import com.biolog.biologserver.auth.google.domain.GoogleIdentity;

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

@Service
public class GoogleIdTokenVerifier implements GoogleTokenVerifier {

    private static final String GOOGLE_JWK_SET_URI = "https://www.googleapis.com/oauth2/v3/certs";
    private static final Set<String> GOOGLE_ISSUERS = Set.of(
            "accounts.google.com",
            "https://accounts.google.com"
    );

    private final GoogleAuthProperties properties;
    private final NimbusJwtDecoder jwtDecoder;

    public GoogleIdTokenVerifier(GoogleAuthProperties properties) {
        this.properties = properties;
        this.jwtDecoder = NimbusJwtDecoder.withJwkSetUri(GOOGLE_JWK_SET_URI).build();

        OAuth2TokenValidator<Jwt> issuerValidator = jwt -> jwt.getIssuer() != null
                && GOOGLE_ISSUERS.contains(jwt.getIssuer().toString())
                ? OAuth2TokenValidatorResult.success()
                : failure("Google ID 토큰의 발급자가 올바르지 않습니다.");
        OAuth2TokenValidator<Jwt> audienceValidator = jwt -> jwt.getAudience().contains(properties.webClientId())
                ? OAuth2TokenValidatorResult.success()
                : failure("Google ID 토큰의 대상이 올바르지 않습니다.");

        this.jwtDecoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(),
                issuerValidator,
                audienceValidator
        ));
    }

    @Override
    public GoogleIdentity verify(String idToken) {
        if (properties.webClientId() == null || properties.webClientId().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Google 로그인 서버 설정이 완료되지 않았습니다."
            );
        }

        try {
            Jwt jwt = jwtDecoder.decode(idToken);
            String subject = jwt.getSubject();
            if (subject == null || subject.isBlank()) {
                throw unauthorized();
            }
            return new GoogleIdentity(subject);
        } catch (JwtException exception) {
            throw unauthorized();
        }
    }

    private OAuth2TokenValidatorResult failure(String description) {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", description, null));
    }

    private ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "유효하지 않거나 만료된 Google 토큰입니다.");
    }
}
