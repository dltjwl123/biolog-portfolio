import { ApiError, apiRequest } from "@/api/client";

export type LegalTermCode = "PRIVACY_COLLECTION" | "AGE_OVER_14";

export interface LegalTermResponse {
  id: number;
  code: LegalTermCode;
  version: string;
  title: string;
  publicUrl: string;
  contentSha256: string;
  required: boolean;
  effectiveAt: string;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === "object" && !Array.isArray(value);
}

function isLegalTermCode(value: unknown): value is LegalTermCode {
  return value === "PRIVACY_COLLECTION" || value === "AGE_OVER_14";
}

function parseLegalTerm(value: unknown): LegalTermResponse {
  if (
    !isRecord(value) ||
    typeof value.id !== "number" ||
    !Number.isInteger(value.id) ||
    !isLegalTermCode(value.code) ||
    typeof value.version !== "string" ||
    typeof value.title !== "string" ||
    typeof value.publicUrl !== "string" ||
    typeof value.contentSha256 !== "string" ||
    typeof value.required !== "boolean" ||
    typeof value.effectiveAt !== "string"
  ) {
    throw new ApiError(
      "약관을 불러오지 못했어요. 다시 시도해주세요.",
      undefined,
      "invalid-response",
    );
  }
  return {
    id: value.id,
    code: value.code,
    version: value.version,
    title: value.title,
    publicUrl: value.publicUrl,
    contentSha256: value.contentSha256,
    required: value.required,
    effectiveAt: value.effectiveAt,
  };
}

export async function getActiveLegalTerms(): Promise<LegalTermResponse[]> {
  const response: unknown = await apiRequest<unknown>("/api/legal/terms", {
    label: "active-legal-terms",
    logResponseBody: false,
  });
  if (!Array.isArray(response)) {
    throw new ApiError(
      "약관을 불러오지 못했어요. 다시 시도해주세요.",
      undefined,
      "invalid-response",
    );
  }
  return response.map(parseLegalTerm);
}
