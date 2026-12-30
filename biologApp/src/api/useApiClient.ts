import { useCallback, useMemo } from "react";

import { ApiError } from "@/api/client";
import { useAuth } from "@/features/auth/contexts/AuthContext";

export interface ApiClient {
  requestOptionalAuth<T>(
    api: OptionalAuthenticationApi,
    request: (accessToken?: string) => Promise<T>,
  ): Promise<T>;
}

export const OPTIONAL_AUTHENTICATION_APIS = {
  communityIdentificationOpinions: "community-identification-opinions",
  mapObservations: "map-observations",
  observationDetail: "observation-detail",
  userActivityPreview: "user-activity-preview",
  userActivityCollection: "user-activity-collection",
  userActivityOpinions: "user-activity-opinions",
} as const;

export type OptionalAuthenticationApi =
  (typeof OPTIONAL_AUTHENTICATION_APIS)[keyof typeof OPTIONAL_AUTHENTICATION_APIS];

const optionalAuthenticationApis = new Set<OptionalAuthenticationApi>(
  Object.values(OPTIONAL_AUTHENTICATION_APIS),
);

export function useApiClient(): ApiClient {
  const { accessToken, invalidateSession } = useAuth();

  const requestOptionalAuth = useCallback(
    async <T,>(
      api: OptionalAuthenticationApi,
      request: (accessToken?: string) => Promise<T>,
    ): Promise<T> => {
      if (!optionalAuthenticationApis.has(api)) {
        throw new Error("정보를 불러오지 못했어요. 잠시 후 다시 시도해주세요.");
      }
      try {
        return await request(accessToken ?? undefined);
      } catch (error: unknown) {
        if (
          accessToken &&
          error instanceof ApiError &&
          error.status === 401
        ) {
          await invalidateSession(accessToken);
          return request(undefined);
        }
        throw error;
      }
    },
    [accessToken, invalidateSession],
  );

  return useMemo<ApiClient>(
    () => ({ requestOptionalAuth }),
    [requestOptionalAuth],
  );
}
