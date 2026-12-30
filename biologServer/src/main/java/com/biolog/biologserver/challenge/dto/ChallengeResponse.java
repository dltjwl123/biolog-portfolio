package com.biolog.biologserver.challenge.dto;

import java.time.Instant;

public record ChallengeResponse(
        String code,
        String category,
        int tier,
        String title,
        String description,
        String badgeIcon,
        long currentCount,
        long targetCount,
        Instant unlockedAt
) {
}
