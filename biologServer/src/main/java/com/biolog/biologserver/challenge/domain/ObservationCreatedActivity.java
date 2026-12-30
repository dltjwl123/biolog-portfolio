package com.biolog.biologserver.challenge.domain;

import java.time.Instant;

import java.util.UUID;

public record ObservationCreatedActivity(
        UUID observationId,
        Integer userId,
        String scientificName,
        Instant occurredAt
) implements ChallengeActivity {
    public ObservationCreatedActivity {
        if (observationId == null || userId == null || occurredAt == null) {
            throw new IllegalArgumentException("관찰 활동의 필수값이 누락되었습니다.");
        }
        if (scientificName == null || scientificName.isBlank()) {
            throw new IllegalArgumentException("관찰 활동에는 학명이 필요합니다.");
        }
        scientificName = scientificName.trim();
    }

    @Override
    public String type() {
        return ChallengeActivityTypes.OBSERVATION_CREATED;
    }

    @Override
    public String creditKey() {
        return observationId.toString();
    }
}
