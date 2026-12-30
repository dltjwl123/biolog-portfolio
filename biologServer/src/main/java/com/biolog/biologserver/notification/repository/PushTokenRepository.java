package com.biolog.biologserver.notification.repository;

import com.biolog.biologserver.notification.domain.PushToken;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PushTokenRepository extends JpaRepository<PushToken, UUID> {
    Optional<PushToken> findByExpoPushToken(String expoPushToken);

    List<PushToken> findAllByUserId(Integer userId);

    @Transactional
    long deleteByExpoPushTokenAndUserId(String expoPushToken, Integer userId);

    @Modifying
    @Transactional
    @Query("""
            delete from PushToken token
            where token.id = :tokenId
              and token.expoPushToken = :expoPushToken
              and token.updatedAt <= :sentAt
            """)
    int deleteIfNotRegisteredAfter(
            @Param("tokenId") UUID tokenId,
            @Param("expoPushToken") String expoPushToken,
            @Param("sentAt") Instant sentAt
    );
}
