package com.biolog.biologserver.moderation.repository;

import com.biolog.biologserver.moderation.domain.ModerationCase;
import com.biolog.biologserver.moderation.domain.ModerationStatus;
import com.biolog.biologserver.moderation.domain.ModerationTargetType;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ModerationCaseRepository extends JpaRepository<ModerationCase, UUID> {
    List<ModerationCase> findAllByStatusAndTargetTypeInOrderByLastReportedAtDesc(
            ModerationStatus status, List<ModerationTargetType> types, org.springframework.data.domain.Pageable pageable);

    Optional<ModerationCase> findByTargetTypeAndTargetId(
            ModerationTargetType targetType,
            String targetId
    );

}
