package com.biolog.biologserver.auth.apple.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.apple.tokens")
public record AppleTokenProperties(
        String teamId,
        String keyId,
        String privateKeyPath,
        String encryptionKey
) {
    // Prevent accidental secret disclosure when configuration objects are logged.
    @Override
    public String toString() {
        return "AppleTokenProperties[redacted]";
    }
}
