package com.biolog.biologserver.auth.kakao.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kakao")
public record KakaoAuthProperties(
        String authorizationUrl,
        String tokenUrl,
        String userInfoUrl,
        String restApiKey,
        String clientSecret,
        String redirectUri,
        String appRedirectUri,
        long registrationTokenExpirationSeconds,
        long loginTicketExpirationSeconds
) {
    public boolean isConfigured() {
        return hasText(authorizationUrl)
                && hasText(tokenUrl)
                && hasText(userInfoUrl)
                && hasText(restApiKey)
                && hasText(clientSecret)
                && hasText(redirectUri)
                && hasText(appRedirectUri)
                && registrationTokenExpirationSeconds > 0
                && loginTicketExpirationSeconds > 0;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
