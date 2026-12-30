package com.biolog.biologserver.moderation.dto;

import com.biolog.biologserver.moderation.domain.ContentReportTargetType;
import com.biolog.biologserver.moderation.domain.ReportReason;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateReportRequest(
        @NotNull ContentReportTargetType targetType,
        @NotBlank @Size(max = 64) String targetId,
        @NotNull ReportReason reason,
        @Size(max = 500) String description
) {
}
