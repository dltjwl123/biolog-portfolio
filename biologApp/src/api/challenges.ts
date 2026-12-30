import { ApiError, apiRequest } from "@/api/client";

export type ChallengeCategory =
  | "observation"
  | "species"
  | "community_identification";

export interface UnlockedChallengeResponse {
  code: string;
  title: string;
  badgeIcon: string;
  unlockedAt: string;
}

export interface ChallengeUpdates {
  newlyUnlocked: UnlockedChallengeResponse[];
}

export interface ChallengeAwareResponse<T> {
  result: T;
  challengeUpdates: ChallengeUpdates;
}

export interface ChallengeResponse {
  code: string;
  category: ChallengeCategory;
  tier: number;
  title: string;
  description: string;
  badgeIcon: string;
  currentCount: number;
  targetCount: number;
  unlockedAt: string | null;
}

export interface ChallengeProgressResponse {
  completedCount: number;
  totalCount: number;
  challenges: ChallengeResponse[];
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === "object" && !Array.isArray(value);
}

function isChallengeCategory(value: unknown): value is ChallengeCategory {
  return (
    value === "observation" ||
    value === "species" ||
    value === "community_identification"
  );
}

function parseChallenge(value: unknown): ChallengeResponse {
  if (
    !isRecord(value) ||
    typeof value.code !== "string" ||
    !isChallengeCategory(value.category) ||
    typeof value.tier !== "number" ||
    typeof value.title !== "string" ||
    typeof value.description !== "string" ||
    typeof value.badgeIcon !== "string" ||
    typeof value.currentCount !== "number" ||
    typeof value.targetCount !== "number" ||
    (typeof value.unlockedAt !== "string" && value.unlockedAt !== null)
  ) {
    throw new ApiError(
      "도전과제를 불러오지 못했어요. 다시 시도해주세요.",
      undefined,
      "invalid-response",
    );
  }
  return {
    code: value.code,
    category: value.category,
    tier: value.tier,
    title: value.title,
    description: value.description,
    badgeIcon: value.badgeIcon,
    currentCount: value.currentCount,
    targetCount: value.targetCount,
    unlockedAt: value.unlockedAt,
  };
}

function parseChallengeProgress(value: unknown): ChallengeProgressResponse {
  if (
    !isRecord(value) ||
    typeof value.completedCount !== "number" ||
    typeof value.totalCount !== "number" ||
    !Array.isArray(value.challenges)
  ) {
    throw new ApiError(
      "도전과제를 불러오지 못했어요. 다시 시도해주세요.",
      undefined,
      "invalid-response",
    );
  }
  return {
    completedCount: value.completedCount,
    totalCount: value.totalCount,
    challenges: value.challenges.map(parseChallenge),
  };
}

export function selectFeaturedChallenge(
  challenges: ChallengeResponse[],
): ChallengeResponse | null {
  return challenges.reduce<ChallengeResponse | null>(
    (featured: ChallengeResponse | null, challenge: ChallengeResponse) => {
      if (challenge.unlockedAt !== null) {
        return featured;
      }
      if (featured === null) {
        return challenge;
      }
      const progress = challenge.currentCount / challenge.targetCount;
      const featuredProgress = featured.currentCount / featured.targetCount;
      return progress > featuredProgress ? challenge : featured;
    },
    null,
  );
}

export async function fetchChallenges(
  accessToken: string,
): Promise<ChallengeProgressResponse> {
  const response = await apiRequest<unknown>("/api/users/me/challenges", {
    accessToken,
    label: "fetch-challenges",
    logResponseBody: false,
  });
  return parseChallengeProgress(response);
}
