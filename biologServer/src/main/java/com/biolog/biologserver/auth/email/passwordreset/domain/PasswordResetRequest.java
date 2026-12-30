package com.biolog.biologserver.auth.email.passwordreset.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "password_reset_request")
public class PasswordResetRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(name = "code_hash", nullable = false, length = 60)
    private String codeHash;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "used_at")
    private LocalDateTime usedAt;

    @Column(name = "failed_attempts", nullable = false, columnDefinition = "integer default 0")
    private int failedAttempts;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected PasswordResetRequest() {
    }

    public PasswordResetRequest(
            String email,
            String codeHash,
            LocalDateTime expiresAt
    ) {
        this.email = email;
        this.codeHash = codeHash;
        this.expiresAt = expiresAt;
    }

    public Integer getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getCodeHash() {
        return codeHash;
    }

    public boolean isCodeExpired(LocalDateTime now) {
        return !expiresAt.isAfter(now);
    }

    public boolean isResetExpired(LocalDateTime now, long expirationSeconds) {
        return verifiedAt == null || !verifiedAt.plusSeconds(expirationSeconds).isAfter(now);
    }

    public boolean isVerified() {
        return verifiedAt != null;
    }

    public boolean isUsed() {
        return usedAt != null;
    }

    public boolean hasReachedAttemptLimit(int maximumAttempts) {
        return failedAttempts >= maximumAttempts;
    }

    public void recordFailedAttempt() {
        failedAttempts += 1;
    }

    public void markVerified(LocalDateTime now) {
        verifiedAt = now;
    }

    public void markUsed(LocalDateTime now) {
        usedAt = now;
    }

    public void invalidate(LocalDateTime now) {
        usedAt = now;
    }

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
