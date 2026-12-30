package com.biolog.biologserver.auth.apple.repository;

import com.biolog.biologserver.auth.apple.domain.AppleLoginChallenge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;

public interface AppleLoginChallengeRepository extends JpaRepository<AppleLoginChallenge, String> {
    @Modifying
    @Query("delete from AppleLoginChallenge c where c.nonce = :nonce and c.expiresAt > :now")
    int consume(@Param("nonce") String nonce, @Param("now") Instant now);

    @Modifying
    @Query("delete from AppleLoginChallenge c where c.expiresAt <= :now")
    void deleteExpired(@Param("now") Instant now);
}
