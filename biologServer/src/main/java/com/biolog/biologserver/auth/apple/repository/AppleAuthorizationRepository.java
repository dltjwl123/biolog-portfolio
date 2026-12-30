package com.biolog.biologserver.auth.apple.repository;

import com.biolog.biologserver.auth.apple.domain.AppleAuthorization;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AppleAuthorizationRepository extends JpaRepository<AppleAuthorization, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AppleAuthorization a where a.subject = :subject")
    Optional<AppleAuthorization> findForUpdate(@Param("subject") String subject);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AppleAuthorization a where a.userId = :userId")
    Optional<AppleAuthorization> findForUpdateByUserId(@Param("userId") Integer userId);

    @Query("select a.subject from AppleAuthorization a where a.userId is null and a.expiresAt < :now")
    List<String> findExpiredSubjects(@Param("now") Instant now);
}
