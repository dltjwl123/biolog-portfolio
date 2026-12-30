import { router } from "expo-router";
import { useCallback, useEffect, useRef, useState } from "react";
import { Platform } from "react-native";

import { ApiError } from "@/api/client";
import type { AcquireAuthOperation } from "@/features/auth/hooks/useAuthOperationLock";
import type { AuthenticationReturnTo } from "@/features/auth/navigation";
import {
  beginKakaoAuth,
  clearPendingKakaoAuth,
  type KakaoAuthMode,
  requestKakaoLoginTicket,
} from "@/features/auth/services/kakaoAuth";
import { KakaoCallbackError } from "@/features/auth/services/kakaoCallback";

interface KakaoAuthFlowState {
  error: string;
  isLoading: boolean;
  start: () => Promise<void>;
}

function getKakaoErrorMessage(error: unknown, mode: KakaoAuthMode): string {
  if (error instanceof ApiError || error instanceof KakaoCallbackError) {
    return error.message;
  }
  return `카카오 ${mode === "login" ? "로그인" : "회원가입"}에 실패했습니다. 잠시 후 다시 시도해주세요.`;
}

export function useKakaoAuthFlow(
  mode: KakaoAuthMode,
  acquireOperation: AcquireAuthOperation,
  returnTo?: AuthenticationReturnTo,
): KakaoAuthFlowState {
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
    beginKakaoAuth(mode, returnTo);
    try {
      const ticket = await requestKakaoLoginTicket();
      if (!ticket) {
        clearPendingKakaoAuth();
        return;
      }
      if (Platform.OS === "ios" && mountedRef.current) {
        // iOS 인증 세션은 콜백을 Linking 이벤트 대신 반환값으로 전달합니다.
        router.replace({ pathname: "/auth/kakao", params: { ticket } });
      }
      // Android는 Linking 이벤트로 이동하므로 여기서 중복 이동하지 않습니다.
    } catch (authError: unknown) {
      clearPendingKakaoAuth();
      if (mountedRef.current) {
        setError(getKakaoErrorMessage(authError, mode));
      }
    } finally {
      releaseOperation();
      if (mountedRef.current) {
        setIsLoading(false);
      }
    }
  }, [
    acquireOperation,
    mode,
    returnTo,
  ]);

  return { error, isLoading, start };
}
