package com.biolog.biologserver.challenge.config;

import com.biolog.biologserver.challenge.domain.ChallengeActivityTypes;
import com.biolog.biologserver.challenge.domain.ChallengeEvaluationMode;
import com.biolog.biologserver.challenge.domain.ChallengeEvaluatorRegistry;
import com.biolog.biologserver.challenge.domain.MetricCalculator;
import com.biolog.biologserver.challenge.domain.MetricCalculatorRegistry;
import com.biolog.biologserver.challenge.domain.MetricThresholdEvaluator;
import com.biolog.biologserver.challenge.repository.ChallengeDefinitionRepository;
import com.biolog.biologserver.challenge.repository.ChallengeEventSubscriptionRepository;
import com.biolog.biologserver.challenge.repository.MetricDefinitionRepository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class ChallengeCatalogInitializerTests {
    @Test
    void rejectsMetricQueryChallengeThatAlsoSubscribesToActivities() {
        ChallengeCatalogInitializer initializer = initializer();
        ChallengeCatalog catalog = new ChallengeCatalog(
                List.of(metric()),
                List.of(challenge(
                        ChallengeEvaluationMode.METRIC_QUERY,
                        "OBSERVATION_COUNT",
                        List.of(ChallengeActivityTypes.OBSERVATION_CREATED)
                ))
        );

        assertThrows(IllegalStateException.class, () -> initializer.validate(catalog));
    }

    @Test
    void rejectsStatefulChallengeThatAlsoUsesPrimaryMetricPath() {
        ChallengeCatalogInitializer initializer = initializer();
        ChallengeCatalog catalog = new ChallengeCatalog(
                List.of(metric()),
                List.of(challenge(
                        ChallengeEvaluationMode.ACTIVITY_STATEFUL,
                        "OBSERVATION_COUNT",
                        List.of(ChallengeActivityTypes.OBSERVATION_CREATED)
                ))
        );

        assertThrows(IllegalStateException.class, () -> initializer.validate(catalog));
    }

    private ChallengeCatalogInitializer initializer() {
        return new ChallengeCatalogInitializer(
                mock(ObjectMapper.class),
                mock(MetricDefinitionRepository.class),
                mock(ChallengeDefinitionRepository.class),
                mock(ChallengeEventSubscriptionRepository.class),
                new MetricCalculatorRegistry(List.of(calculator())),
                new ChallengeEvaluatorRegistry(List.of(new MetricThresholdEvaluator()))
        );
    }

    private ChallengeCatalog.Metric metric() {
        return new ChallengeCatalog.Metric(
                "OBSERVATION_COUNT",
                "OBSERVATION_COUNT",
                "{}",
                true
        );
    }

    private ChallengeCatalog.Challenge challenge(
            ChallengeEvaluationMode mode,
            String metricCode,
            List<String> activityTypes
    ) {
        return new ChallengeCatalog.Challenge(
                "TEST_CHALLENGE",
                "test",
                1,
                mode,
                MetricThresholdEvaluator.TYPE,
                metricCode,
                1L,
                "{}",
                "테스트",
                "테스트 도전과제",
                "🧪",
                true,
                1,
                1,
                activityTypes
        );
    }

    private MetricCalculator calculator() {
        return new MetricCalculator() {
            @Override
            public String type() {
                return "OBSERVATION_COUNT";
            }

            @Override
            public java.util.Set<String> supportedActivityTypes() {
                return java.util.Set.of(ChallengeActivityTypes.OBSERVATION_CREATED);
            }

            @Override
            public long calculate(Integer userId) {
                return 0;
            }
        };
    }
}
