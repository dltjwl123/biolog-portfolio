package com.biolog.biologserver.challenge.service;

import com.biolog.biologserver.challenge.config.ChallengeCatalog;
import com.biolog.biologserver.challenge.domain.ChallengeActivityTypes;
import com.biolog.biologserver.challenge.domain.ChallengeDefinition;
import com.biolog.biologserver.challenge.domain.ChallengeEvaluationContext;
import com.biolog.biologserver.challenge.domain.ChallengeEvaluationMode;
import com.biolog.biologserver.challenge.domain.MetricCalculator;
import com.biolog.biologserver.challenge.domain.MetricCalculatorRegistry;
import com.biolog.biologserver.challenge.domain.MetricDefinition;
import com.biolog.biologserver.challenge.domain.MetricThresholdEvaluator;
import com.biolog.biologserver.challenge.domain.ObservationCountCalculator;
import com.biolog.biologserver.challenge.domain.ObservationCreatedActivity;
import com.biolog.biologserver.observation.domain.Observation;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChallengeServiceTests {
    private static final Instant NOW = Instant.parse("2026-09-01T01:00:00Z");

    @Test
    void registryFindsEveryCalculatorForAnActivity() {
        MetricCalculator observationCount = calculator("OBSERVATION_COUNT", 3);
        MetricCalculator speciesCount = calculator("DISTINCT_SPECIES_COUNT", 2);
        MetricCalculatorRegistry registry = new MetricCalculatorRegistry(List.of(
                observationCount,
                speciesCount
        ));

        List<String> calculatorTypes = registry
                .findByActivityType(ChallengeActivityTypes.OBSERVATION_CREATED)
                .stream()
                .map(MetricCalculator::type)
                .sorted()
                .toList();

        assertEquals(
                List.of("DISTINCT_SPECIES_COUNT", "OBSERVATION_COUNT"),
                calculatorTypes
        );
        assertEquals(3, registry.require("OBSERVATION_COUNT").calculate(7));
    }

    @Test
    void registryRejectsDuplicateCalculatorTypes() {
        assertThrows(IllegalStateException.class, () -> new MetricCalculatorRegistry(List.of(
                calculator("OBSERVATION_COUNT", 1),
                calculator("OBSERVATION_COUNT", 2)
        )));
    }

    @Test
    void metricThresholdEvaluatorUsesDefinitionTarget() {
        MetricDefinition metricDefinition = MetricDefinition.create(
                new ChallengeCatalog.Metric(
                        ObservationCountCalculator.TYPE,
                        ObservationCountCalculator.TYPE,
                        "{}",
                        true
                )
        );
        ChallengeDefinition definition = ChallengeDefinition.create(
                new ChallengeCatalog.Challenge(
                        "OBSERVATION_5",
                        "observation",
                        2,
                        ChallengeEvaluationMode.METRIC_QUERY,
                        MetricThresholdEvaluator.TYPE,
                        ObservationCountCalculator.TYPE,
                        5L,
                        "{}",
                        "관찰 루키",
                        "관찰 기록을 5회 남겨보세요.",
                        "📷",
                        true,
                        2,
                        1,
                        List.of()
                ),
                metricDefinition
        );
        MetricThresholdEvaluator evaluator = new MetricThresholdEvaluator();
        ObservationCreatedActivity activity = new ObservationCreatedActivity(
                UUID.randomUUID(),
                7,
                "Acer palmatum",
                NOW
        );

        assertFalse(evaluator.evaluate(
                definition,
                new ChallengeEvaluationContext(activity, 4, "{}", Map.of())
        ).unlocked());
        assertTrue(evaluator.evaluate(
                definition,
                new ChallengeEvaluationContext(activity, 5, "{}", Map.of())
        ).unlocked());
    }

    private MetricCalculator calculator(String type, long value) {
        return new MetricCalculator() {
            @Override
            public String type() {
                return type;
            }

            @Override
            public Set<String> supportedActivityTypes() {
                return Set.of(ChallengeActivityTypes.OBSERVATION_CREATED);
            }

            @Override
            public long calculate(Integer userId) {
                return value;
            }
        };
    }
}
