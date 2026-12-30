package com.biolog.biologserver.challenge.domain;

import com.biolog.biologserver.user.domain.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "user_challenge_activity_receipts",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_challenge_activity_receipt",
                columnNames = {"user_id", "challenge_code", "activity_type", "activity_key"}
        )
)
public class UserChallengeActivityReceipt {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_user_challenge_activity_receipt_user")
    )
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "challenge_code",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_user_challenge_activity_receipt_definition")
    )
    private ChallengeDefinition challengeDefinition;

    @Column(name = "activity_type", nullable = false, length = 64)
    private String activityType;

    @Column(name = "activity_key", nullable = false, length = 255)
    private String activityKey;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected UserChallengeActivityReceipt() {
    }

    public static UserChallengeActivityReceipt create(
            User user,
            ChallengeDefinition definition,
            ChallengeActivity activity,
            Instant createdAt
    ) {
        UserChallengeActivityReceipt receipt = new UserChallengeActivityReceipt();
        receipt.id = UUID.randomUUID();
        receipt.user = user;
        receipt.challengeDefinition = definition;
        receipt.activityType = activity.type();
        receipt.activityKey = activity.creditKey();
        receipt.occurredAt = activity.occurredAt();
        receipt.createdAt = createdAt;
        return receipt;
    }
}
