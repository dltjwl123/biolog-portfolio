import { apiRequest } from "@/api/client";

export type ReportTargetType =
  | "OBSERVATION"
  | "IDENTIFICATION_OPINION";

export type ReportReason =
  | "INAPPROPRIATE_IMAGE"
  | "ABUSE_OR_HATE"
  | "HARASSMENT"
  | "FALSE_OR_SPAM"
  | "PERSONAL_INFORMATION"
  | "OTHER";

export interface CreateReportResponse {
  reportId: string;
  caseId: string;
}

export async function createReport(request: {
  accessToken: string;
  targetType: ReportTargetType;
  targetId: string;
  reason: ReportReason;
  description: string;
}): Promise<CreateReportResponse> {
  return apiRequest<CreateReportResponse>("/api/reports", {
    method: "POST",
    accessToken: request.accessToken,
    json: {
      targetType: request.targetType,
      targetId: request.targetId,
      reason: request.reason,
      description: request.description,
    },
    label: "create-content-report",
    logResponseBody: false,
  });
}
