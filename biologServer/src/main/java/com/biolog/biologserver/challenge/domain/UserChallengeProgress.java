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
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "user_challenge_progress",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_challenge_progress",
                columnNames = {"user_id", "challenge_code"}
        )
)
public class UserChallengeProgress {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_user_challenge_progress_user")
    )
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "challenge_code",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_user_challenge_progress_definition")
    )
    private ChallengeDefinition challengeDefinition;

    @Column(name = "current_value", nullable = false)
    private long currentValue;

    @Column(name = "state_json", nullable = false, length = 4_000)
    private String stateJson;

    @Column(name = "definition_version", nullable = false)
    private int definitionVersion;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserChallengeProgress() {
    }

    public static UserChallengeProgress create(
            User user,
            ChallengeDefinition definition,
            Instant updatedAt
    ) {
        UserChallengeProgress progress = new UserChallengeProgress();
        progress.id = UUID.randomUUID();
        progress.user = user;
        progress.challengeDefinition = definition;
        progress.stateJson = "{}";
        progress.definitionVersion = definition.getDefinitionVersion();
        progress.updatedAt = updatedAt;
        return progress;
    }

    public void apply(ChallengeEvaluation evaluation, int newDefinitionVersion, Instant occurredAt) {
        currentValue = evaluation.currentValue();
        stateJson = evaluation.stateJson();
        definitionVersion = newDefinitionVersion;
        updatedAt = occurredAt;
    }

    public String getChallengeCode() { return challengeDefinition.getChallengeCode(); }
    public long getCurrentValue() { return currentValue; }
    public String getStateJson() { return stateJson; }
}
