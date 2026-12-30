package com.biolog.biologserver.challenge.dto;

import java.util.List;

public record ChallengeProgressResponse(
        int completedCount,
        int totalCount,
        List<ChallengeResponse> challenges
) {
}
