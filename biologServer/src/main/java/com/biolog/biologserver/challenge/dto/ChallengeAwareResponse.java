package com.biolog.biologserver.challenge.dto;

public record ChallengeAwareResponse<T>(T result, ChallengeUpdates challengeUpdates) {
    public static <T> ChallengeAwareResponse<T> of(T result, ChallengeUpdates challengeUpdates) {
        return new ChallengeAwareResponse<>(result, challengeUpdates);
    }
}
