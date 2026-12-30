package com.biolog.biologserver.moderation.dto;

import com.biolog.biologserver.moderation.domain.ContentReport;
import com.biolog.biologserver.moderation.domain.ModerationAction;
import com.biolog.biologserver.moderation.domain.ModerationCase;
import com.biolog.biologserver.moderation.domain.ModerationStatus;
import com.biolog.biologserver.moderation.domain.ModerationTargetType;
import com.biolog.biologserver.moderation.domain.ReportReason;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ModerationCaseDetailResponse(
        UUID caseId,
        ModerationTargetType targetType,
        String targetId,
        ModerationStatus status,
        int reportCount,
        Instant firstReportedAt,
        Instant lastReportedAt,
        Map<String, Object> snapshot,
        List<ReportItem> reports,
        List<ActionItem> actions,
        Integer ownerUserId, List<String> imageUrls, boolean targetAvailable, boolean targetChanged
) {
    public static ModerationCaseDetailResponse from(
            ModerationCase moderationCase,
            Map<String, Object> snapshot,
            List<ContentReport> reports,
            List<ModerationAction> actions
    ) {
        return new ModerationCaseDetailResponse(
                moderationCase.getId(),
                moderationCase.getTargetType(),
                moderationCase.getTargetId(),
                moderationCase.getStatus(),
                moderationCase.getReportCount(),
                moderationCase.getFirstReportedAt(),
                moderationCase.getLastReportedAt(),
                snapshot,
                reports.stream().map(ReportItem::from).toList(),
                actions.stream().map(ActionItem::from).toList(), null, List.of(), false, false
        );
    }

    public ModerationCaseDetailResponse withTarget(Integer owner, List<String> urls, boolean available, boolean changed) {
        return new ModerationCaseDetailResponse(caseId, targetType, targetId, status, reportCount, firstReportedAt,
                lastReportedAt, snapshot, reports, actions, owner, urls, available, changed);
    }

    public record ReportItem(
            UUID reportId,
            Integer reporterId,
            ReportReason reason,
            String description,
            Instant createdAt
    ) {
        static ReportItem from(ContentReport report) {
            return new ReportItem(
                    report.getId(),
                    report.getReporter() == null ? null : report.getReporter().getId(),
                    report.getReason(),
                    report.getDescription(),
                    report.getCreatedAt()
            );
        }
    }

    public record ActionItem(
            ModerationStatus previousStatus,
            ModerationStatus nextStatus,
            String actor,
            String requestId,
            String note,
            Instant createdAt
    ) {
        static ActionItem from(ModerationAction action) {
            return new ActionItem(
                    action.getPreviousStatus(),
                    action.getNextStatus(),
                    action.getActor(),
                    action.getRequestId(),
                    action.getNote(),
                    action.getCreatedAt()
            );
        }
    }
}
