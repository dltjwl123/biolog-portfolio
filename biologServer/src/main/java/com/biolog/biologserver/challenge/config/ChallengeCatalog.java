package com.biolog.biologserver.challenge.config;

import com.biolog.biologserver.challenge.domain.ChallengeEvaluationMode;

import java.util.List;

public record ChallengeCatalog(List<Metric> metrics, List<Challenge> challenges) {
    public ChallengeCatalog {
        metrics = List.copyOf(metrics);
        challenges = List.copyOf(challenges);
    }

    public record Metric(String code, String calculatorType, String configJson, boolean active) {
    }

    public record Challenge(
            String code,
            String category,
            int tier,
            ChallengeEvaluationMode evaluationMode,
            String evaluatorType,
            String metricCode,
            Long targetValue,
            String configJson,
            String title,
            String description,
            String badgeIcon,
            boolean active,
            int catalogOrder,
            int definitionVersion,
            List<String> activityTypes
    ) {
        public Challenge {
            activityTypes = activityTypes == null ? List.of() : List.copyOf(activityTypes);
        }
    }
}
