package com.biolog.biologserver.accountdeletion.repository;

import com.biolog.biologserver.accountdeletion.domain.AccountDeletionRequest;
import com.biolog.biologserver.accountdeletion.domain.AccountDeletionStatus;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountDeletionRequestRepository
        extends JpaRepository<AccountDeletionRequest, UUID> {

    @Query("""
            select request.id
            from AccountDeletionRequest request
            where request.status = :pending
               or (request.status = :processing and request.lastAttemptAt < :staleBefore)
            """)
    List<UUID> findProcessableIds(
            @Param("pending") AccountDeletionStatus pending,
            @Param("processing") AccountDeletionStatus processing,
            @Param("staleBefore") Instant staleBefore
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select request
            from AccountDeletionRequest request
            where request.id = :id
              and request.userId is not null
              and (request.status = :pending
                   or (request.status = :processing and request.lastAttemptAt < :staleBefore))
            """)
    Optional<AccountDeletionRequest> findClaimableForUpdate(
            @Param("id") UUID id,
            @Param("pending") AccountDeletionStatus pending,
            @Param("processing") AccountDeletionStatus processing,
            @Param("staleBefore") Instant staleBefore
    );

    long deleteByExpiresAtBefore(Instant cutoff);
}
