import { apiRequest } from "@/api/client";

export type ProfileReportField = "NICKNAME" | "PHOTO";

export type ProfileReportReason =
  | "INAPPROPRIATE_IMAGE"
  | "ABUSE_OR_HATE"
  | "HARASSMENT"
  | "FALSE_OR_SPAM"
  | "PERSONAL_INFORMATION"
  | "OTHER";

export interface CreateProfileReportResponse {
  reportId: string;
  caseId: string;
}

export async function createProfileReport(request: {
  accessToken: string;
  userId: number;
  field: ProfileReportField;
  reason: ProfileReportReason;
  description: string;
}): Promise<CreateProfileReportResponse> {
  return apiRequest<CreateProfileReportResponse>("/api/profile-reports", {
    method: "POST",
    accessToken: request.accessToken,
    json: {
      userId: request.userId,
      field: request.field,
      reason: request.reason,
      description: request.description,
    },
    label: "create-profile-report",
    logResponseBody: false,
  });
}
