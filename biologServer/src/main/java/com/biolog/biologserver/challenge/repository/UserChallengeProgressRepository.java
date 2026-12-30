package com.biolog.biologserver.challenge.repository;

import com.biolog.biologserver.challenge.domain.UserChallengeProgress;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserChallengeProgressRepository extends JpaRepository<UserChallengeProgress, UUID> {
    Optional<UserChallengeProgress> findByUser_IdAndChallengeDefinition_ChallengeCode(
            Integer userId,
            String challengeCode
    );

    List<UserChallengeProgress> findAllByUser_Id(Integer userId);
}
