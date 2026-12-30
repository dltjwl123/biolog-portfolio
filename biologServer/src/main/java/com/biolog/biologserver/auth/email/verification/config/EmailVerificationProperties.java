package com.biolog.biologserver.auth.email.verification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.email-verification")
public record EmailVerificationProperties(
        long expirationSeconds,
        String sender,
        String senderName,
        String replyTo
) {
}
