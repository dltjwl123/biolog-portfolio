package com.biolog.biologserver.challenge.domain;

public record ChallengeEvaluation(
        long currentValue,
        String stateJson,
        boolean unlocked
) {
    public ChallengeEvaluation {
        if (currentValue < 0 || stateJson == null) {
            throw new IllegalArgumentException("도전과제 평가 결과가 유효하지 않습니다.");
        }
    }
}
