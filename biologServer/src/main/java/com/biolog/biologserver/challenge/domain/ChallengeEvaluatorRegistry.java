package com.biolog.biologserver.challenge.domain;

import org.springframework.stereotype.Component;

import java.util.function.Function;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class ChallengeEvaluatorRegistry {
    private final Map<String, ChallengeEvaluator> evaluators;

    public ChallengeEvaluatorRegistry(List<ChallengeEvaluator> evaluators) {
        this.evaluators = evaluators.stream()
                .collect(Collectors.toUnmodifiableMap(
                        ChallengeEvaluator::type,
                        Function.identity()
                ));
    }

    public ChallengeEvaluator require(String type) {
        ChallengeEvaluator evaluator = evaluators.get(type);
        if (evaluator == null) {
            throw new IllegalStateException("등록되지 않은 도전과제 평가 방식입니다: " + type);
        }
        return evaluator;
    }
}
