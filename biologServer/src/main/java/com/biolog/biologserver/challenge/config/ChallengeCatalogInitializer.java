package com.biolog.biologserver.challenge.config;

import com.biolog.biologserver.challenge.domain.ChallengeDefinition;
import com.biolog.biologserver.challenge.domain.ChallengeEvaluationMode;
import com.biolog.biologserver.challenge.domain.ChallengeEvaluatorRegistry;
import com.biolog.biologserver.challenge.domain.ChallengeEventSubscription;
import com.biolog.biologserver.challenge.domain.MetricCalculatorRegistry;
import com.biolog.biologserver.challenge.domain.MetricDefinition;
import com.biolog.biologserver.challenge.repository.ChallengeDefinitionRepository;
import com.biolog.biologserver.challenge.repository.ChallengeEventSubscriptionRepository;
import com.biolog.biologserver.challenge.repository.MetricDefinitionRepository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.function.Function;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class ChallengeCatalogInitializer implements ApplicationRunner {
    private final ObjectMapper objectMapper;
    private final MetricDefinitionRepository metricRepository;
    private final ChallengeDefinitionRepository challengeRepository;
    private final ChallengeEventSubscriptionRepository subscriptionRepository;
    private final MetricCalculatorRegistry calculatorRegistry;
    private final ChallengeEvaluatorRegistry evaluatorRegistry;

    public ChallengeCatalogInitializer(
            ObjectMapper objectMapper,
            MetricDefinitionRepository metricRepository,
            ChallengeDefinitionRepository challengeRepository,
            ChallengeEventSubscriptionRepository subscriptionRepository,
            MetricCalculatorRegistry calculatorRegistry,
            ChallengeEvaluatorRegistry evaluatorRegistry
    ) {
        this.objectMapper = objectMapper;
        this.metricRepository = metricRepository;
        this.challengeRepository = challengeRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.calculatorRegistry = calculatorRegistry;
        this.evaluatorRegistry = evaluatorRegistry;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) throws IOException {
        ChallengeCatalog catalog;
        try (var input = new ClassPathResource("challenge-catalog.json").getInputStream()) {
            catalog = objectMapper.readValue(input, ChallengeCatalog.class);
        }
        validate(catalog);

        for (ChallengeCatalog.Metric item : catalog.metrics()) {
            MetricDefinition definition = metricRepository.findById(item.code())
                    .orElseGet(() -> MetricDefinition.create(item));
            definition.synchronize(item);
            metricRepository.save(definition);
        }
        metricRepository.flush();

        for (ChallengeCatalog.Challenge item : catalog.challenges()) {
            MetricDefinition metricDefinition = item.metricCode() == null
                    ? null
                    : metricRepository.findById(item.metricCode())
                            .orElseThrow(() -> new IllegalStateException(
                                    "도전과제가 알 수 없는 지표를 참조합니다: " + item.code()
                            ));
            ChallengeDefinition definition = challengeRepository.findById(item.code())
                    .orElseGet(() -> ChallengeDefinition.create(item, metricDefinition));
            definition.synchronize(item, metricDefinition);
            definition = challengeRepository.save(definition);
            synchronizeSubscriptions(item, definition);
        }
        challengeRepository.flush();
        subscriptionRepository.flush();
    }

    private void synchronizeSubscriptions(
            ChallengeCatalog.Challenge item,
            ChallengeDefinition definition
    ) {
        Map<String, ChallengeEventSubscription> existing = subscriptionRepository
                .findAllByChallengeDefinition_ChallengeCode(item.code())
                .stream()
                .collect(Collectors.toMap(
                        ChallengeEventSubscription::getActivityType,
                        Function.identity()
                ));
        existing.forEach((activityType, subscription) -> {
            if (!item.activityTypes().contains(activityType)) {
                subscriptionRepository.delete(subscription);
            }
        });
        item.activityTypes().stream()
                .filter(activityType -> !existing.containsKey(activityType))
                .map(activityType -> ChallengeEventSubscription.create(
                        definition,
                        activityType
                ))
                .forEach(subscriptionRepository::save);
    }

    void validate(ChallengeCatalog catalog) {
        if (catalog.metrics().isEmpty() || catalog.challenges().isEmpty()) {
            throw new IllegalStateException("도전과제 카탈로그는 지표와 도전과제를 포함해야 합니다.");
        }
        long metricCodeCount = catalog.metrics().stream()
                .map(ChallengeCatalog.Metric::code)
                .distinct()
                .count();
        long challengeCodeCount = catalog.challenges().stream()
                .map(ChallengeCatalog.Challenge::code)
                .distinct()
                .count();
        if (metricCodeCount != catalog.metrics().size()
                || challengeCodeCount != catalog.challenges().size()) {
            throw new IllegalStateException("도전과제 카탈로그에 중복 코드가 있습니다.");
        }
        catalog.metrics().forEach(metric -> calculatorRegistry.require(
                metric.calculatorType()
        ));
        for (ChallengeCatalog.Challenge challenge : catalog.challenges()) {
            evaluatorRegistry.require(challenge.evaluatorType());
            if (challenge.targetValue() == null || challenge.targetValue() <= 0) {
                throw new IllegalStateException(
                        "도전과제 목표값이 유효하지 않습니다: " + challenge.code()
                );
            }
            if (challenge.evaluationMode() == null) {
                throw new IllegalStateException(
                        "도전과제 평가 방식이 필요합니다: " + challenge.code()
                );
            }
            if (challenge.evaluationMode() == ChallengeEvaluationMode.METRIC_QUERY) {
                boolean knownMetric = challenge.metricCode() != null
                        && catalog.metrics().stream().anyMatch(
                                metric -> metric.code().equals(challenge.metricCode())
                        );
                if (!knownMetric) {
                    throw new IllegalStateException(
                            "도전과제가 알 수 없는 지표를 참조합니다: " + challenge.code()
                    );
                }
                if (!challenge.activityTypes().isEmpty()) {
                    throw new IllegalStateException(
                            "쿼리형 도전과제는 활동을 직접 구독할 수 없습니다: "
                                    + challenge.code()
                    );
                }
            } else if (challenge.metricCode() != null) {
                throw new IllegalStateException(
                        "상태형 도전과제는 주 지표를 참조할 수 없습니다: "
                                + challenge.code()
                );
            } else if (challenge.activityTypes().isEmpty()) {
                throw new IllegalStateException(
                        "상태형 도전과제에는 활동 구독이 필요합니다: " + challenge.code()
                );
            }
        }
    }
}
