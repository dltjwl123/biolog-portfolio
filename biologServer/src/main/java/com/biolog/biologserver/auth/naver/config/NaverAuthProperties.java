package com.biolog.biologserver.auth.naver.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.naver")
public record NaverAuthProperties(
        String baseUrl,
        long registrationTokenExpirationSeconds
) {
}
