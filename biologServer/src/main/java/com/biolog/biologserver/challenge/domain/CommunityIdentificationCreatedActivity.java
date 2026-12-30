package com.biolog.biologserver.challenge.domain;

import java.time.Instant;

import java.util.UUID;

public record CommunityIdentificationCreatedActivity(
        UUID opinionId,
        Integer userId,
        UUID observationId,
        Integer observerId,
        Instant occurredAt
) implements ChallengeActivity {
    public CommunityIdentificationCreatedActivity {
        if (opinionId == null || userId == null || observationId == null
                || observerId == null || occurredAt == null) {
            throw new IllegalArgumentException("동정 활동의 필수값이 누락되었습니다.");
        }
    }

    @Override
    public String type() {
        return ChallengeActivityTypes.COMMUNITY_IDENTIFICATION_CREATED;
    }

    @Override
    public String creditKey() {
        return observationId.toString();
    }
}
