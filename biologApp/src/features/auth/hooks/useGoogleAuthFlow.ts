import { useCallback, useEffect, useRef, useState } from "react";
import {
  isErrorWithCode,
  statusCodes,
} from "react-native-nitro-google-signin";

import { googleLogin } from "@/api/auth";
import { ApiError } from "@/api/client";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { useRegistrationDraft } from "@/features/auth/contexts/RegistrationDraftContext";
import type { AcquireAuthOperation } from "@/features/auth/hooks/useAuthOperationLock";
import {
  completeAuthentication,
  continueProfileCompletion,
  type AuthenticationReturnTo,
} from "@/features/auth/navigation";
import { requestGoogleIdToken } from "@/features/auth/services/googleAuth";

type GoogleAuthMode = "login" | "signup";

function getGoogleErrorMessage(error: unknown, mode: GoogleAuthMode): string {
  if (error instanceof ApiError) {
    return error.message;
  }
  if (isErrorWithCode(error)) {
    switch (error.code) {
      case statusCodes.PLAY_SERVICES_NOT_AVAILABLE:
        return "Google Play 서비스를 사용할 수 없습니다. 업데이트 후 다시 시도해주세요.";
      case statusCodes.DEVELOPER_ERROR:
        return "Google 로그인에 실패했습니다. 잠시 후 다시 시도해주세요.";
      case statusCodes.IN_PROGRESS:
        return "Google 로그인이 이미 진행 중입니다.";
      case statusCodes.SIGN_IN_CANCELLED:
        return "Google 인증이 취소되어 로그인하지 못했습니다.";
    }
  }
  return `Google ${mode === "login" ? "로그인" : "회원가입"}에 실패했습니다. 잠시 후 다시 시도해주세요.`;
}

export function useGoogleAuthFlow(
  mode: GoogleAuthMode,
  acquireOperation: AcquireAuthOperation,
  returnTo?: AuthenticationReturnTo,
) {
  const { establishSession } = useAuth();
  const { setGoogleRegistrationToken } = useRegistrationDraft();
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
    let stage: "google-auth" | "backend-login" | "session" = "google-auth";
    try {
      const idToken: string | null = await requestGoogleIdToken();
      if (!mountedRef.current) {
        return;
      }
      if (!idToken) {
        setError("Google 인증이 취소되어 로그인하지 못했습니다.");
        return;
      }

      stage = "backend-login";
      const result = await googleLogin(idToken);
      if (!mountedRef.current) {
        return;
      }

      if (result.registrationRequired) {
        setGoogleRegistrationToken(result.registrationToken);
        continueProfileCompletion(returnTo);
        return;
      }

      stage = "session";
      await establishSession({
        accessToken: result.accessToken,
        refreshToken: result.refreshToken,
        user: result.user,
      });
      completeAuthentication(returnTo);
    } catch (authError: unknown) {
      if (__DEV__) {
        // Log only the stage and known codes, never native messages or tokens.
        const code: string =
          authError instanceof ApiError
            ? authError.kind
            : isErrorWithCode(authError) &&
                Object.values(statusCodes).some(
                  (knownCode: string): boolean => knownCode === authError.code,
                )
              ? authError.code
              : "unknown";
        console.info("[Google Auth] failed", { stage, code });
      }
      if (mountedRef.current) {
        setError(getGoogleErrorMessage(authError, mode));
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
    setGoogleRegistrationToken,
  ]);

  return { error, isLoading, start };
}
