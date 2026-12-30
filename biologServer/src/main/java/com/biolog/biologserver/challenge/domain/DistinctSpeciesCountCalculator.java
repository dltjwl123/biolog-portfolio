package com.biolog.biologserver.challenge.domain;

import com.biolog.biologserver.observation.repository.ObservationRepository;

import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class DistinctSpeciesCountCalculator implements MetricCalculator {
    public static final String TYPE = "DISTINCT_SPECIES_COUNT";

    private final ObservationRepository observationRepository;

    public DistinctSpeciesCountCalculator(ObservationRepository observationRepository) {
        this.observationRepository = observationRepository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public Set<String> supportedActivityTypes() {
        return Set.of(ChallengeActivityTypes.OBSERVATION_CREATED);
    }

    @Override
    public long calculate(Integer userId) {
        return observationRepository.countDistinctSpeciesByUserId(userId);
    }
}
