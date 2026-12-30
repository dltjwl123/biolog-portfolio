import { useCallback, useEffect, useRef, useState } from "react";

import { appleLogin, type AppleLoginResponse } from "@/api/auth";
import { ApiError } from "@/api/client";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { useRegistrationDraft } from "@/features/auth/contexts/RegistrationDraftContext";
import type {
  AcquireAuthOperation,
  ReleaseAuthOperation,
} from "@/features/auth/hooks/useAuthOperationLock";
import {
  completeAuthentication,
  continueProfileCompletion,
  type AuthenticationReturnTo,
} from "@/features/auth/navigation";
import { requestAppleCredential, type AppleCredential } from "@/features/auth/services/appleAuth";

type AppleAuthMode = "login" | "signup";

function getAppleErrorMessage(error: unknown, mode: AppleAuthMode): string {
  if (error instanceof ApiError) {
    return error.message;
  }
  if (
    error instanceof Error &&
    (error.message === "이 기기에서는 Apple 로그인을 사용할 수 없습니다." ||
      error.message === "Apple 인증 정보를 받지 못했습니다.")
  ) {
    return error.message;
  }
  return `Apple ${mode === "login" ? "로그인" : "회원가입"}에 실패했습니다. 잠시 후 다시 시도해주세요.`;
}

export function useAppleAuthFlow(
  mode: AppleAuthMode,
  acquireOperation: AcquireAuthOperation,
  returnTo?: AuthenticationReturnTo,
): { error: string; isLoading: boolean; start: () => Promise<void> } {
  const { establishSession } = useAuth();
  const { setAppleRegistrationToken } = useRegistrationDraft();
  const mountedRef = useRef<boolean>(true);
  const [error, setError] = useState<string>("");
  const [isLoading, setIsLoading] = useState<boolean>(false);

  useEffect((): (() => void) => {
    mountedRef.current = true;
    return (): void => {
      mountedRef.current = false;
    };
  }, []);

  const start = useCallback(async (): Promise<void> => {
    const releaseOperation: ReleaseAuthOperation | null = acquireOperation();
    if (!releaseOperation) {
      return;
    }

    setIsLoading(true);
    setError("");
    try {
      const credential: AppleCredential | null = await requestAppleCredential();
      if (!credential || !mountedRef.current) {
        return;
      }

      const result: AppleLoginResponse = await appleLogin(
        credential.idToken, credential.nonce, credential.authorizationCode,
      );
      if (!mountedRef.current) {
        return;
      }

      if (result.registrationRequired) {
        setAppleRegistrationToken(result.registrationToken);
        continueProfileCompletion(returnTo);
        return;
      }

      await establishSession({
        accessToken: result.accessToken,
        refreshToken: result.refreshToken,
        user: result.user,
      });
      if (mountedRef.current) {
        completeAuthentication(returnTo);
      }
    } catch (authError: unknown) {
      if (mountedRef.current) {
        setError(getAppleErrorMessage(authError, mode));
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
    setAppleRegistrationToken,
  ]);

  return { error, isLoading, start };
}
