package com.biolog.biologserver.challenge.repository;

import com.biolog.biologserver.user.domain.User;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.Repository;

import java.util.Optional;

public interface ChallengeUserLockRepository extends Repository<User, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from User user where user.id = :userId")
    Optional<User> lockById(@Param("userId") Integer userId);
}
