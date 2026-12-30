package com.biolog.biologserver.challenge.repository;

import com.biolog.biologserver.challenge.domain.UserChallengeActivityReceipt;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UserChallengeActivityReceiptRepository
        extends JpaRepository<UserChallengeActivityReceipt, UUID> {
    boolean existsByUser_IdAndChallengeDefinition_ChallengeCodeAndActivityTypeAndActivityKey(
            Integer userId,
            String challengeCode,
            String activityType,
            String activityKey
    );
}
