package com.biolog.biologserver.auth.email.verification.domain;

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
@Table(name = "email_verification")
public class EmailVerification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "code_hash", nullable = false, length = 60)
    private String codeHash;

    @Column(nullable = false, length = 40)
    private String purpose;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "failed_attempts", nullable = false, columnDefinition = "integer default 0")
    private int failedAttempts;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected EmailVerification() {
    }

    public EmailVerification(String email, String codeHash, LocalDateTime expiresAt) {
        this(email, codeHash, expiresAt, EmailVerificationPurpose.EMAIL_SIGN_UP);
    }

    public EmailVerification(
            String email,
            String codeHash,
            LocalDateTime expiresAt,
            EmailVerificationPurpose purpose
    ) {
        this.email = email;
        this.codeHash = codeHash;
        this.expiresAt = expiresAt;
        this.purpose = purpose.name();
    }

    public void renew(String codeHash, LocalDateTime expiresAt) {
        renew(codeHash, expiresAt, EmailVerificationPurpose.EMAIL_SIGN_UP);
    }

    public void renew(
            String codeHash,
            LocalDateTime expiresAt,
            EmailVerificationPurpose purpose
    ) {
        this.codeHash = codeHash;
        this.expiresAt = expiresAt;
        this.purpose = purpose.name();
        this.verifiedAt = null;
        this.failedAttempts = 0;
    }

    public boolean isExpired(LocalDateTime now) {
        return !expiresAt.isAfter(now);
    }

    public void markVerified(LocalDateTime now) {
        this.verifiedAt = now;
    }

    public boolean isVerifiedFor(EmailVerificationPurpose expectedPurpose) {
        return verifiedAt != null && hasPurpose(expectedPurpose);
    }

    public boolean hasPurpose(EmailVerificationPurpose expectedPurpose) {
        return expectedPurpose.name().equals(purpose);
    }

    public boolean hasReachedAttemptLimit(int maximumAttempts) {
        return failedAttempts >= maximumAttempts;
    }

    public void recordFailedAttempt() {
        failedAttempts += 1;
    }

    public String getCodeHash() {
        return codeHash;
    }

    public String getEmail() {
        return email;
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
