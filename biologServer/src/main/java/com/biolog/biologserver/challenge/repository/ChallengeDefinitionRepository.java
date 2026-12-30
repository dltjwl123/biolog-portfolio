package com.biolog.biologserver.challenge.repository;

import com.biolog.biologserver.challenge.domain.ChallengeDefinition;
import com.biolog.biologserver.challenge.domain.ChallengeEvaluationMode;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ChallengeDefinitionRepository extends JpaRepository<ChallengeDefinition, String> {
    List<ChallengeDefinition> findAllByActiveTrueOrderByCatalogOrderAsc();

    List<ChallengeDefinition> findAllByActiveTrueAndEvaluationModeAndMetricDefinition_MetricCodeInOrderByCatalogOrderAsc(
            ChallengeEvaluationMode evaluationMode,
            Collection<String> metricCodes
    );
}
