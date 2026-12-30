package com.biolog.biologserver.auth.apple.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.apple")
public record AppleAuthProperties(
        String bundleId,
        long registrationTokenExpirationSeconds
) {
}
