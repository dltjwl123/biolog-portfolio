package com.biolog.biologserver.challenge.service;

import com.biolog.biologserver.challenge.domain.ChallengeActivity;
import com.biolog.biologserver.challenge.domain.ChallengeDefinition;
import com.biolog.biologserver.challenge.domain.ChallengeEvaluation;
import com.biolog.biologserver.challenge.domain.ChallengeEvaluationContext;
import com.biolog.biologserver.challenge.domain.ChallengeEvaluationMode;
import com.biolog.biologserver.challenge.domain.ChallengeEvaluatorRegistry;
import com.biolog.biologserver.challenge.domain.ChallengeEventSubscription;
import com.biolog.biologserver.challenge.domain.MetricCalculator;
import com.biolog.biologserver.challenge.domain.MetricCalculatorRegistry;
import com.biolog.biologserver.challenge.domain.MetricDefinition;
import com.biolog.biologserver.challenge.domain.UserAchievement;
import com.biolog.biologserver.challenge.domain.UserChallengeActivityReceipt;
import com.biolog.biologserver.challenge.domain.UserChallengeProgress;
import com.biolog.biologserver.challenge.dto.ChallengeProgressResponse;
import com.biolog.biologserver.challenge.dto.ChallengeResponse;
import com.biolog.biologserver.challenge.dto.ChallengeUpdates;
import com.biolog.biologserver.challenge.dto.UnlockedChallengeResponse;
import com.biolog.biologserver.challenge.repository.ChallengeDefinitionRepository;
import com.biolog.biologserver.challenge.repository.ChallengeEventSubscriptionRepository;
import com.biolog.biologserver.challenge.repository.ChallengeUserLockRepository;
import com.biolog.biologserver.challenge.repository.MetricDefinitionRepository;
import com.biolog.biologserver.challenge.repository.UserAchievementRepository;
import com.biolog.biologserver.challenge.repository.UserChallengeActivityReceiptRepository;
import com.biolog.biologserver.challenge.repository.UserChallengeProgressRepository;
import com.biolog.biologserver.user.domain.User;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Function;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ChallengeService {
    private final MetricCalculatorRegistry calculatorRegistry;
    private final ChallengeEvaluatorRegistry evaluatorRegistry;
    private final MetricDefinitionRepository metricDefinitionRepository;
    private final ChallengeDefinitionRepository challengeDefinitionRepository;
    private final ChallengeEventSubscriptionRepository subscriptionRepository;
    private final UserChallengeProgressRepository progressRepository;
    private final UserChallengeActivityReceiptRepository receiptRepository;
    private final UserAchievementRepository achievementRepository;
    private final ChallengeUserLockRepository userLockRepository;
    private final Clock clock;

    @Autowired
    public ChallengeService(
            MetricCalculatorRegistry calculatorRegistry,
            ChallengeEvaluatorRegistry evaluatorRegistry,
            MetricDefinitionRepository metricDefinitionRepository,
            ChallengeDefinitionRepository challengeDefinitionRepository,
            ChallengeEventSubscriptionRepository subscriptionRepository,
            UserChallengeProgressRepository progressRepository,
            UserChallengeActivityReceiptRepository receiptRepository,
            UserAchievementRepository achievementRepository,
            ChallengeUserLockRepository userLockRepository
    ) {
        this(
                calculatorRegistry,
                evaluatorRegistry,
                metricDefinitionRepository,
                challengeDefinitionRepository,
                subscriptionRepository,
                progressRepository,
                receiptRepository,
                achievementRepository,
                userLockRepository,
                Clock.systemUTC()
        );
    }

    ChallengeService(
            MetricCalculatorRegistry calculatorRegistry,
            ChallengeEvaluatorRegistry evaluatorRegistry,
            MetricDefinitionRepository metricDefinitionRepository,
            ChallengeDefinitionRepository challengeDefinitionRepository,
            ChallengeEventSubscriptionRepository subscriptionRepository,
            UserChallengeProgressRepository progressRepository,
            UserChallengeActivityReceiptRepository receiptRepository,
            UserAchievementRepository achievementRepository,
            ChallengeUserLockRepository userLockRepository,
            Clock clock
    ) {
        this.calculatorRegistry = calculatorRegistry;
        this.evaluatorRegistry = evaluatorRegistry;
        this.metricDefinitionRepository = metricDefinitionRepository;
        this.challengeDefinitionRepository = challengeDefinitionRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.progressRepository = progressRepository;
        this.receiptRepository = receiptRepository;
        this.achievementRepository = achievementRepository;
        this.userLockRepository = userLockRepository;
        this.clock = clock;
    }

    @Transactional
    public ChallengeUpdates process(ChallengeActivity activity) {
        User user = lockUser(activity.userId());
        Map<String, Long> changedMetricValues = calculateMetricsForActivity(
                user.getId(),
                activity.type()
        );
        List<UnlockedChallengeResponse> unlocked = new ArrayList<>();
        unlocked.addAll(evaluateMetricChallenges(user, activity, changedMetricValues));
        unlocked.addAll(evaluateSubscribedChallenges(user, activity));
        return new ChallengeUpdates(unlocked);
    }

    @Transactional
    public ChallengeProgressResponse findProgress(Integer userId) {
        User user = lockUser(userId);
        Instant now = clock.instant();
        List<ChallengeDefinition> definitions = challengeDefinitionRepository
                .findAllByActiveTrueOrderByCatalogOrderAsc();
        Map<String, Long> metricValues = calculateMetrics(
                userId,
                metricDefinitionsReferencedBy(definitions)
        );
        unlockExistingMetricChallenges(user, definitions, metricValues, now);

        Map<String, Long> directProgressValues = progressRepository.findAllByUser_Id(userId)
                .stream()
                .collect(Collectors.toMap(
                        UserChallengeProgress::getChallengeCode,
                        UserChallengeProgress::getCurrentValue
                ));
        Map<String, Instant> unlockedAtByCode = achievementRepository
                .findAllByUser_Id(userId)
                .stream()
                .collect(Collectors.toMap(
                        UserAchievement::getChallengeCode,
                        UserAchievement::getUnlockedAt
                ));
        List<ChallengeResponse> challenges = definitions.stream()
                .map(definition -> toResponse(
                        definition,
                        metricValues,
                        directProgressValues,
                        unlockedAtByCode
                ))
                .toList();
        int completedCount = Math.toIntExact(challenges.stream()
                .filter(challenge -> challenge.unlockedAt() != null)
                .count());
        return new ChallengeProgressResponse(completedCount, challenges.size(), challenges);
    }

    private Map<String, Long> calculateMetricsForActivity(
            Integer userId,
            String activityType
    ) {
        Set<String> calculatorTypes = calculatorRegistry.findByActivityType(activityType)
                .stream()
                .map(MetricCalculator::type)
                .collect(Collectors.toSet());
        if (calculatorTypes.isEmpty()) {
            return Map.of();
        }
        List<MetricDefinition> definitions = metricDefinitionRepository.findAllByActiveTrue()
                .stream()
                .filter(definition -> calculatorTypes.contains(definition.getCalculatorType()))
                .toList();
        return calculateMetrics(userId, definitions);
    }

    private Map<String, Long> calculateMetrics(
            Integer userId,
            Collection<MetricDefinition> definitions
    ) {
        Map<String, Long> valuesByCalculatorType = new LinkedHashMap<>();
        Map<String, Long> valuesByMetricCode = new LinkedHashMap<>();
        for (MetricDefinition definition : definitions) {
            long value = valuesByCalculatorType.computeIfAbsent(
                    definition.getCalculatorType(),
                    type -> calculatorRegistry.require(type).calculate(userId)
            );
            valuesByMetricCode.put(definition.getMetricCode(), value);
        }
        return Map.copyOf(valuesByMetricCode);
    }

    private Collection<MetricDefinition> metricDefinitionsReferencedBy(
            List<ChallengeDefinition> definitions
    ) {
        Set<String> metricCodes = definitions.stream()
                .filter(definition -> definition.getEvaluationMode()
                        == ChallengeEvaluationMode.METRIC_QUERY)
                .map(ChallengeDefinition::getMetricCode)
                .filter(code -> code != null)
                .collect(Collectors.toSet());
        if (metricCodes.isEmpty()) {
            return List.of();
        }
        Map<String, MetricDefinition> activeDefinitions = metricDefinitionRepository
                .findAllByActiveTrue()
                .stream()
                .collect(Collectors.toMap(MetricDefinition::getMetricCode, Function.identity()));
        return metricCodes.stream()
                .map(code -> {
                    MetricDefinition definition = activeDefinitions.get(code);
                    if (definition == null) {
                        throw new IllegalStateException("활성 지표 정의를 찾을 수 없습니다: " + code);
                    }
                    return definition;
                })
                .toList();
    }

    private List<UnlockedChallengeResponse> evaluateMetricChallenges(
            User user,
            ChallengeActivity activity,
            Map<String, Long> metricValues
    ) {
        if (metricValues.isEmpty()) {
            return List.of();
        }
        List<ChallengeDefinition> definitions = challengeDefinitionRepository
                .findAllByActiveTrueAndEvaluationModeAndMetricDefinition_MetricCodeInOrderByCatalogOrderAsc(
                        ChallengeEvaluationMode.METRIC_QUERY,
                        metricValues.keySet()
                );
        List<UnlockedChallengeResponse> unlocked = new ArrayList<>();
        for (ChallengeDefinition definition : definitions) {
            if (!definition.isActiveAt(activity.occurredAt())) {
                continue;
            }
            long currentValue = metricValues.get(definition.getMetricCode());
            ChallengeEvaluation evaluation = evaluatorRegistry
                    .require(definition.getEvaluatorType())
                    .evaluate(
                            definition,
                            new ChallengeEvaluationContext(
                                    activity,
                                    currentValue,
                                    "{}",
                                    metricValues
                            )
                    );
            unlockIfEligible(user, definition, activity.occurredAt(), evaluation)
                    .ifPresent(unlocked::add);
        }
        return unlocked;
    }

    private void unlockExistingMetricChallenges(
            User user,
            List<ChallengeDefinition> definitions,
            Map<String, Long> metricValues,
            Instant now
    ) {
        for (ChallengeDefinition definition : definitions) {
            String metricCode = definition.getMetricCode();
            if (definition.getEvaluationMode() != ChallengeEvaluationMode.METRIC_QUERY
                    || metricCode == null
                    || !definition.isActiveAt(now)) {
                continue;
            }
            long currentValue = metricValues.getOrDefault(metricCode, 0L);
            ChallengeEvaluation evaluation = evaluatorRegistry
                    .require(definition.getEvaluatorType())
                    .evaluate(
                            definition,
                            new ChallengeEvaluationContext(
                                    null,
                                    currentValue,
                                    "{}",
                                    metricValues
                            )
                    );
            unlockIfEligible(user, definition, now, evaluation);
        }
    }

    private List<UnlockedChallengeResponse> evaluateSubscribedChallenges(
            User user,
            ChallengeActivity activity
    ) {
        Set<String> challengeCodes = subscriptionRepository
                .findAllByActivityType(activity.type())
                .stream()
                .map(ChallengeEventSubscription::getChallengeCode)
                .collect(Collectors.toSet());
        if (challengeCodes.isEmpty()) {
            return List.of();
        }
        List<ChallengeDefinition> definitions = challengeDefinitionRepository
                .findAllById(challengeCodes)
                .stream()
                .filter(definition -> definition.getEvaluationMode()
                        == ChallengeEvaluationMode.ACTIVITY_STATEFUL)
                .filter(definition -> definition.isActiveAt(activity.occurredAt()))
                .sorted((left, right) -> Integer.compare(
                        left.getCatalogOrder(),
                        right.getCatalogOrder()
                ))
                .toList();
        Map<String, Long> metricValues = calculateMetrics(
                user.getId(),
                metricDefinitionRepository.findAllByActiveTrue()
        );
        List<UnlockedChallengeResponse> unlocked = new ArrayList<>();
        for (ChallengeDefinition definition : definitions) {
            if (!claimChallengeActivity(user, activity, definition)) {
                continue;
            }
            UserChallengeProgress progress = progressRepository
                    .findByUser_IdAndChallengeDefinition_ChallengeCode(
                            user.getId(),
                            definition.getChallengeCode()
                    )
                    .orElseGet(() -> UserChallengeProgress.create(
                            user,
                            definition,
                            activity.occurredAt()
                    ));
            ChallengeEvaluation evaluation = evaluatorRegistry
                    .require(definition.getEvaluatorType())
                    .evaluate(
                            definition,
                            new ChallengeEvaluationContext(
                                    activity,
                                    progress.getCurrentValue(),
                                    progress.getStateJson(),
                                    metricValues
                            )
                    );
            progress.apply(
                    evaluation,
                    definition.getDefinitionVersion(),
                    activity.occurredAt()
            );
            progressRepository.saveAndFlush(progress);
            unlockIfEligible(user, definition, activity.occurredAt(), evaluation)
                    .ifPresent(unlocked::add);
        }
        return unlocked;
    }

    private boolean claimChallengeActivity(
            User user,
            ChallengeActivity activity,
            ChallengeDefinition definition
    ) {
        boolean alreadyProcessed = receiptRepository
                .existsByUser_IdAndChallengeDefinition_ChallengeCodeAndActivityTypeAndActivityKey(
                        user.getId(),
                        definition.getChallengeCode(),
                        activity.type(),
                        activity.creditKey()
                );
        if (alreadyProcessed) {
            return false;
        }
        receiptRepository.saveAndFlush(UserChallengeActivityReceipt.create(
                user,
                definition,
                activity,
                clock.instant()
        ));
        return true;
    }

    private java.util.Optional<UnlockedChallengeResponse> unlockIfEligible(
            User user,
            ChallengeDefinition definition,
            Instant unlockedAt,
            ChallengeEvaluation evaluation
    ) {
        if (!evaluation.unlocked() || achievementRepository
                .existsByUser_IdAndChallengeDefinition_ChallengeCode(
                        user.getId(),
                        definition.getChallengeCode()
                )) {
            return java.util.Optional.empty();
        }
        achievementRepository.saveAndFlush(UserAchievement.create(
                user,
                definition,
                unlockedAt
        ));
        return java.util.Optional.of(UnlockedChallengeResponse.from(
                definition,
                unlockedAt
        ));
    }

    private ChallengeResponse toResponse(
            ChallengeDefinition definition,
            Map<String, Long> metricValues,
            Map<String, Long> directProgressValues,
            Map<String, Instant> unlockedAtByCode
    ) {
        long currentValue = definition.getEvaluationMode()
                == ChallengeEvaluationMode.ACTIVITY_STATEFUL
                ? directProgressValues.getOrDefault(definition.getChallengeCode(), 0L)
                : metricValues.getOrDefault(definition.getMetricCode(), 0L);
        long targetValue = definition.getTargetValue() == null
                ? Math.max(1, currentValue)
                : definition.getTargetValue();
        Instant unlockedAt = unlockedAtByCode.get(definition.getChallengeCode());
        long displayedValue = unlockedAt == null
                ? Math.min(currentValue, targetValue)
                : targetValue;
        return new ChallengeResponse(
                definition.getChallengeCode(),
                definition.getCategoryCode(),
                definition.getTier(),
                definition.getTitle(),
                definition.getDescription(),
                definition.getBadgeIcon(),
                displayedValue,
                targetValue,
                unlockedAt
        );
    }

    private User lockUser(Integer userId) {
        return userLockRepository.lockById(userId)
                .orElseThrow(() -> new IllegalStateException(
                        "도전과제 사용자를 찾을 수 없습니다."
                ));
    }
}
