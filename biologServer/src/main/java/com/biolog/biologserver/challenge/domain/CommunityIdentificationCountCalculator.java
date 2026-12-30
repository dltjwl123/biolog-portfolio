package com.biolog.biologserver.challenge.domain;

import com.biolog.biologserver.communityidentification.repository.CommunityIdentificationOpinionRepository;

import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class CommunityIdentificationCountCalculator implements MetricCalculator {
    public static final String TYPE = "COMMUNITY_IDENTIFICATION_COUNT";

    private final CommunityIdentificationOpinionRepository opinionRepository;

    public CommunityIdentificationCountCalculator(
            CommunityIdentificationOpinionRepository opinionRepository
    ) {
        this.opinionRepository = opinionRepository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public Set<String> supportedActivityTypes() {
        return Set.of(ChallengeActivityTypes.COMMUNITY_IDENTIFICATION_CREATED);
    }

    @Override
    public long calculate(Integer userId) {
        return opinionRepository.countDistinctEligibleObservationTargets(userId);
    }
}
