package com.biolog.biologserver.challenge.domain;

import org.springframework.stereotype.Component;

@Component
public class MetricThresholdEvaluator implements ChallengeEvaluator {
    public static final String TYPE = "METRIC_THRESHOLD";

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public ChallengeEvaluation evaluate(
            ChallengeDefinition definition,
            ChallengeEvaluationContext context
    ) {
        Long targetValue = definition.getTargetValue();
        if (targetValue == null || targetValue <= 0) {
            throw new IllegalStateException(
                    "지표 임계값 도전과제에는 양수 목표값이 필요합니다: "
                            + definition.getChallengeCode()
            );
        }
        return new ChallengeEvaluation(
                context.currentValue(),
                context.stateJson(),
                context.currentValue() >= targetValue
        );
    }
}
