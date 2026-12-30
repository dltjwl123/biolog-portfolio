package com.biolog.biologserver.moderation.dto;

import com.biolog.biologserver.moderation.domain.ProfileReportField;
import com.biolog.biologserver.moderation.domain.ReportReason;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateProfileReportRequest(
        @NotNull @Positive Integer userId,
        @NotNull ProfileReportField field,
        @NotNull ReportReason reason,
        @Size(max = 500) String description
) {
}
