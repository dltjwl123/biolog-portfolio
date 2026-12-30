package com.biolog.biologserver.challenge.dto;

import com.biolog.biologserver.challenge.domain.ChallengeDefinition;

import java.time.Instant;

public record UnlockedChallengeResponse(
        String code,
        String title,
        String badgeIcon,
        Instant unlockedAt
) {
    public static UnlockedChallengeResponse from(ChallengeDefinition definition, Instant unlockedAt) {
        return new UnlockedChallengeResponse(
                definition.getChallengeCode(),
                definition.getTitle(),
                definition.getBadgeIcon(),
                unlockedAt
        );
    }
}
