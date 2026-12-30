package com.biolog.biologserver.challenge.repository;

import com.biolog.biologserver.challenge.domain.UserAchievement;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UserAchievementRepository extends JpaRepository<UserAchievement, UUID> {
    List<UserAchievement> findAllByUser_Id(Integer userId);

    boolean existsByUser_IdAndChallengeDefinition_ChallengeCode(
            Integer userId,
            String challengeCode
    );
}
