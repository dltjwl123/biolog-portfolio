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
        name = "user_achievements",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_achievement_code",
                columnNames = {"user_id", "challenge_code"}
        )
)
public class UserAchievement {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_user_achievement_user")
    )
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "challenge_code",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_user_achievement_definition")
    )
    private ChallengeDefinition challengeDefinition;

    @Column(name = "unlocked_at", nullable = false, updatable = false)
    private Instant unlockedAt;

    protected UserAchievement() {
    }

    public static UserAchievement create(
            User user,
            ChallengeDefinition definition,
            Instant unlockedAt
    ) {
        UserAchievement achievement = new UserAchievement();
        achievement.id = UUID.randomUUID();
        achievement.user = user;
        achievement.challengeDefinition = definition;
        achievement.unlockedAt = unlockedAt;
        return achievement;
    }

    public String getChallengeCode() { return challengeDefinition.getChallengeCode(); }
    public Instant getUnlockedAt() { return unlockedAt; }
}
