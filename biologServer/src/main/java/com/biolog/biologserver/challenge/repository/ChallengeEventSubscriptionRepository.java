package com.biolog.biologserver.challenge.repository;

import com.biolog.biologserver.challenge.domain.ChallengeEventSubscription;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ChallengeEventSubscriptionRepository
        extends JpaRepository<ChallengeEventSubscription, UUID> {
    List<ChallengeEventSubscription> findAllByActivityType(String activityType);

    List<ChallengeEventSubscription> findAllByChallengeDefinition_ChallengeCode(
            String challengeCode
    );
}
