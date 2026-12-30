package com.biolog.biologserver.challenge.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.UUID;

@Entity
@Table(
        name = "challenge_event_subscriptions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_challenge_event_subscription",
                columnNames = {"challenge_code", "activity_type"}
        ),
        indexes = @Index(
                name = "idx_challenge_event_subscription_activity",
                columnList = "activity_type, challenge_code"
        )
)
public class ChallengeEventSubscription {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "challenge_code",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_challenge_event_subscription_definition")
    )
    private ChallengeDefinition challengeDefinition;

    @Column(name = "activity_type", nullable = false, length = 64)
    private String activityType;

    protected ChallengeEventSubscription() {
    }

    public static ChallengeEventSubscription create(
            ChallengeDefinition challengeDefinition,
            String activityType
    ) {
        ChallengeEventSubscription subscription = new ChallengeEventSubscription();
        subscription.id = UUID.randomUUID();
        subscription.challengeDefinition = challengeDefinition;
        subscription.activityType = activityType;
        return subscription;
    }

    public String getChallengeCode() {
        return challengeDefinition.getChallengeCode();
    }
    public String getActivityType() { return activityType; }
}
