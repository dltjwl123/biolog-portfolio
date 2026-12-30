package com.biolog.biologserver.auth.apple.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "apple_login_challenge")
public class AppleLoginChallenge {
    @Id
    @Column(length = 36)
    private String nonce;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected AppleLoginChallenge() {}

    public AppleLoginChallenge(String nonce, Instant expiresAt) {
        this.nonce = nonce;
        this.expiresAt = expiresAt;
    }
}
