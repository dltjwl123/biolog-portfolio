package com.biolog.biologserver.moderation.repository;

import com.biolog.biologserver.moderation.domain.ModerationAction;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ModerationActionRepository extends JpaRepository<ModerationAction, UUID> {
    List<ModerationAction> findAllByModerationCaseIdOrderByCreatedAtAsc(UUID caseId);
}
