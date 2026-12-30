package com.biolog.biologserver.challenge.domain;

public interface ChallengeEvaluator {
    String type();

    ChallengeEvaluation evaluate(
            ChallengeDefinition definition,
            ChallengeEvaluationContext context
    );
}
