package com.biolog.biologserver.auth.apple.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

@Entity
@Table(name = "apple_authorization")
public class AppleAuthorization {
    @Id
    @Column(length = 255)
    private String subject;
    @Column(name = "encrypted_refresh_token", columnDefinition = "text")
    private String encryptedRefreshToken;
    @Column(name = "user_id", unique = true)
    private Integer userId;
    @Column(name = "expires_at")
    private Instant expiresAt;
    @Version
    private Long version;

    protected AppleAuthorization() {}

    public AppleAuthorization(String subject) {
        this.subject = subject;
    }

    public String getSubject() { return subject; }
    public String getEncryptedRefreshToken() { return encryptedRefreshToken; }
    public Instant getExpiresAt() { return expiresAt; }
    public Integer getUserId() { return userId; }

    public void replaceToken(String encryptedToken, Integer userId, Instant expiresAt) {
        this.encryptedRefreshToken = encryptedToken;
        this.userId = userId;
        this.expiresAt = expiresAt;
    }

    public void attach(Integer userId) {
        this.userId = userId;
        this.expiresAt = null;
    }

    public void markRevoked() {
        encryptedRefreshToken = null;
    }
}
