import { useCallback, useEffect, useRef, useState } from "react";

import { naverLogin } from "@/api/auth";
import { ApiError } from "@/api/client";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { useRegistrationDraft } from "@/features/auth/contexts/RegistrationDraftContext";
import type { AcquireAuthOperation } from "@/features/auth/hooks/useAuthOperationLock";
import {
  completeAuthentication,
  continueProfileCompletion,
  type AuthenticationReturnTo,
} from "@/features/auth/navigation";
import { requestNaverAccessToken } from "@/features/auth/services/naverAuth";

type NaverAuthMode = "login" | "signup";

function getNaverErrorMessage(error: unknown, mode: NaverAuthMode): string {
  if (error instanceof ApiError) {
    return error.message;
  }
  return `네이버 ${mode === "login" ? "로그인" : "회원가입"}에 실패했습니다. 잠시 후 다시 시도해주세요.`;
}

export function useNaverAuthFlow(
  mode: NaverAuthMode,
  acquireOperation: AcquireAuthOperation,
  returnTo?: AuthenticationReturnTo,
) {
  const { establishSession } = useAuth();
  const { setNaverRegistrationToken } = useRegistrationDraft();
  const mountedRef = useRef(true);
  const [error, setError] = useState("");
  const [isLoading, setIsLoading] = useState(false);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const start = useCallback(async (): Promise<void> => {
    const releaseOperation = acquireOperation();
    if (!releaseOperation) {
      return;
    }

    setIsLoading(true);
    setError("");
    try {
      const accessToken = await requestNaverAccessToken();
      if (!accessToken || !mountedRef.current) {
        return;
      }

      const result = await naverLogin(accessToken);
      if (!mountedRef.current) {
        return;
      }

      if (result.registrationRequired) {
        setNaverRegistrationToken(result.registrationToken);
        continueProfileCompletion(returnTo);
        return;
      }

      await establishSession({
        accessToken: result.accessToken,
        refreshToken: result.refreshToken,
        user: result.user,
      });
      completeAuthentication(returnTo);
    } catch (authError: unknown) {
      if (mountedRef.current) {
        setError(getNaverErrorMessage(authError, mode));
      }
    } finally {
      releaseOperation();
      if (mountedRef.current) {
        setIsLoading(false);
      }
    }
  }, [
    acquireOperation,
    establishSession,
    mode,
    returnTo,
    setNaverRegistrationToken,
  ]);

  return { error, isLoading, start };
}
