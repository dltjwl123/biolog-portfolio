package com.biolog.biologserver.accountdeletion.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "account_deletion_requests")
public class AccountDeletionRequest {
    @Id
    private UUID id;

    @Column(name = "user_id")
    private Integer userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AccountDeletionStatus status;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    protected AccountDeletionRequest() {
    }

    private AccountDeletionRequest(UUID id, Integer userId, Instant requestedAt) {
        this.id = id;
        this.userId = userId;
        this.status = AccountDeletionStatus.PENDING;
        this.requestedAt = requestedAt;
    }

    public static AccountDeletionRequest pending(Integer userId, Instant requestedAt) {
        return new AccountDeletionRequest(UUID.randomUUID(), userId, requestedAt);
    }

    public void startProcessing(Instant attemptedAt) {
        if (status == AccountDeletionStatus.COMPLETED || userId == null) {
            throw new IllegalStateException("완료된 계정 삭제 요청은 다시 처리할 수 없습니다.");
        }
        status = AccountDeletionStatus.PROCESSING;
        lastAttemptAt = attemptedAt;
        attemptCount++;
    }

    public void returnToPending() {
        if (status == AccountDeletionStatus.COMPLETED) {
            return;
        }
        status = AccountDeletionStatus.PENDING;
    }

    public void complete(Instant completedAt, Instant expiresAt) {
        if (status != AccountDeletionStatus.PROCESSING) {
            throw new IllegalStateException("처리 중인 계정 삭제 요청만 완료할 수 있습니다.");
        }
        this.userId = null;
        this.status = AccountDeletionStatus.COMPLETED;
        this.completedAt = completedAt;
        this.expiresAt = expiresAt;
    }

    public UUID getId() {
        return id;
    }

    public Integer getUserId() {
        return userId;
    }

    public AccountDeletionStatus getStatus() {
        return status;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getLastAttemptAt() {
        return lastAttemptAt;
    }

    public int getAttemptCount() { return attemptCount; }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
