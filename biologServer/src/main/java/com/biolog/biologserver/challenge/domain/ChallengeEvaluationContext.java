package com.biolog.biologserver.challenge.domain;

import java.util.Map;

public record ChallengeEvaluationContext(
        ChallengeActivity activity,
        long currentValue,
        String stateJson,
        Map<String, Long> metricValues
) {
    public ChallengeEvaluationContext {
        metricValues = Map.copyOf(metricValues);
    }
}
