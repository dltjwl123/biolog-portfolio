package com.biolog.biologserver.moderation.dto;

import com.biolog.biologserver.moderation.domain.ModerationCase;
import com.biolog.biologserver.moderation.domain.ModerationStatus;
import com.biolog.biologserver.moderation.domain.ModerationTargetType;

import java.time.Instant;
import java.util.UUID;

public record ModerationCaseSummaryResponse(
        UUID caseId,
        ModerationTargetType targetType,
        String targetId,
        ModerationStatus status,
        int reportCount,
        Instant firstReportedAt,
        Instant lastReportedAt
) {
    public static ModerationCaseSummaryResponse from(ModerationCase moderationCase) {
        return new ModerationCaseSummaryResponse(
                moderationCase.getId(),
                moderationCase.getTargetType(),
                moderationCase.getTargetId(),
                moderationCase.getStatus(),
                moderationCase.getReportCount(),
                moderationCase.getFirstReportedAt(),
                moderationCase.getLastReportedAt()
        );
    }
}
