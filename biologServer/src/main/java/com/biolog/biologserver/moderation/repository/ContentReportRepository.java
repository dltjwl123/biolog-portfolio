package com.biolog.biologserver.moderation.repository;

import com.biolog.biologserver.moderation.domain.ContentReport;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ContentReportRepository extends JpaRepository<ContentReport, UUID> {
    boolean existsByModerationCaseIdAndReporterId(UUID caseId, Integer reporterId);

    @EntityGraph(attributePaths = "reporter")
    List<ContentReport> findAllByModerationCaseIdOrderByCreatedAtAsc(UUID caseId);
}
