package com.biolog.biologserver.accountdeletion.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AccountDeletionRequestTests {

    @Test
    void transitionsFromPendingToProcessingToCompleted() {
        Instant requestedAt = Instant.parse("2026-09-29T00:00:00Z");
        Instant attemptedAt = requestedAt.plusSeconds(10);
        Instant completedAt = attemptedAt.plusSeconds(10);
        Instant expiresAt = completedAt.plusSeconds(365L * 24 * 60 * 60);
        AccountDeletionRequest request = AccountDeletionRequest.pending(42, requestedAt);

        request.startProcessing(attemptedAt);
        request.complete(completedAt, expiresAt);

        assertNotNull(request.getId());
        assertNull(request.getUserId());
        assertEquals(AccountDeletionStatus.COMPLETED, request.getStatus());
        assertEquals(requestedAt, request.getRequestedAt());
        assertEquals(attemptedAt, request.getLastAttemptAt());
        assertEquals(completedAt, request.getCompletedAt());
        assertEquals(expiresAt, request.getExpiresAt());
    }

    @Test
    void rejectsCompletionBeforeProcessing() {
        Instant now = Instant.parse("2026-09-29T00:00:00Z");
        AccountDeletionRequest request = AccountDeletionRequest.pending(42, now);

        assertThrows(
                IllegalStateException.class,
                () -> request.complete(now, now.plusSeconds(1))
        );
    }
}
