package com.biolog.biologserver.moderation.dto;

import java.util.UUID;

public record CreateReportResponse(UUID reportId, UUID caseId) {
}
