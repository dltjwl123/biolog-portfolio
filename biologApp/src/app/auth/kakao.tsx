import { useLocalSearchParams } from "expo-router";
import { useEffect, useRef, useState } from "react";
import {
  ActivityIndicator,
  Pressable,
  StyleSheet,
  Text,
  View,
} from "react-native";
import { SafeAreaView } from "react-native-safe-area-context";

import { kakaoLogin, type KakaoLoginResponse } from "@/api/auth";
import { ApiError } from "@/api/client";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { useRegistrationDraft } from "@/features/auth/contexts/RegistrationDraftContext";
import {
  completeAuthentication,
  replaceCallbackWithProfileCompletion,
  switchToLogin,
  switchToSignup,
} from "@/features/auth/navigation";
import {
  clearPendingKakaoAuth,
  getPendingKakaoAuth,
  type PendingKakaoAuth,
} from "@/features/auth/services/kakaoAuth";

function singleParameter(value: string | string[] | undefined): string | null {
  return typeof value === "string" && value.length > 0 ? value : null;
}

export default function KakaoCallbackScreen() {
  const parameters = useLocalSearchParams<{
    error?: string | string[];
    ticket?: string | string[];
  }>();
  const { establishSession } = useAuth();
  const { setKakaoRegistrationToken } = useRegistrationDraft();
  const [pendingAuth] = useState<PendingKakaoAuth | null>(() =>
    getPendingKakaoAuth(),
  );
  const mountedRef = useRef<boolean>(false);
  const startedTicketRef = useRef<string | null>(null);
  const callbackError = singleParameter(parameters.error);
  const ticket = singleParameter(parameters.ticket);
  const [error, setError] = useState(() => {
    if (callbackError === "authorization_failed") {
      return "카카오 로그인이 취소되었습니다.";
    }
    return callbackError || !ticket
      ? "카카오 로그인 결과를 확인할 수 없습니다."
      : "";
  });

  useEffect(() => {
    // Strict Mode와 context 갱신으로 효과가 재실행돼도 진행 중인 요청을 유지합니다.
    mountedRef.current = true;
    const cleanup = (): void => {
      mountedRef.current = false;
    };

    if (callbackError || !ticket) {
      startedTicketRef.current = null;
      clearPendingKakaoAuth();
      return cleanup;
    }
    if (startedTicketRef.current === ticket) {
      return cleanup;
    }
    startedTicketRef.current = ticket;

    const isCurrentRequest = (): boolean =>
      mountedRef.current && startedTicketRef.current === ticket;
    const completeLogin = async (): Promise<void> => {
      try {
        const result: KakaoLoginResponse = await kakaoLogin(ticket);
        if (!isCurrentRequest()) {
          return;
        }

        const returnTo = pendingAuth?.returnTo;
        if (result.registrationRequired) {
          setKakaoRegistrationToken(result.registrationToken);
          clearPendingKakaoAuth();
          replaceCallbackWithProfileCompletion(returnTo);
          return;
        }

        await establishSession({
          accessToken: result.accessToken,
          refreshToken: result.refreshToken,
          user: result.user,
        });
        if (isCurrentRequest()) {
          clearPendingKakaoAuth();
          completeAuthentication(returnTo);
        }
      } catch (loginError: unknown) {
        if (isCurrentRequest()) {
          clearPendingKakaoAuth();
          setError(
            loginError instanceof ApiError
              ? loginError.message
              : "카카오 로그인에 실패했습니다. 다시 시도해주세요.",
          );
        }
      }
    };

    void completeLogin();
    return cleanup;
  }, [
    establishSession,
    callbackError,
    pendingAuth,
    setKakaoRegistrationToken,
    ticket,
  ]);

  return (
    <SafeAreaView style={styles.safeArea}>
      <View style={styles.container}>
        {error ? (
          <>
            <Text style={styles.title}>카카오 인증을 완료하지 못했습니다</Text>
            <Text style={styles.error}>{error}</Text>
            <Pressable
              accessibilityRole="button"
              onPress={() => {
                if (pendingAuth?.mode === "signup") {
                  switchToSignup(pendingAuth.returnTo);
                  return;
                }
                switchToLogin(pendingAuth?.returnTo);
              }}
              style={styles.button}
            >
              <Text style={styles.buttonText}>다시 시도하기</Text>
            </Pressable>
          </>
        ) : (
          <>
            <ActivityIndicator color="#4CAF50" size="large" />
            <Text style={styles.status}>카카오 로그인을 완료하는 중...</Text>
          </>
        )}
      </View>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: "#FFFFFF" },
  container: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    paddingHorizontal: 24,
  },
  title: { color: "#191919", fontSize: 20, fontWeight: "700" },
  error: {
    marginTop: 12,
    color: "#D92D20",
    fontSize: 14,
    textAlign: "center",
  },
  status: { marginTop: 16, color: "#666666", fontSize: 15 },
  button: {
    marginTop: 24,
    borderRadius: 12,
    backgroundColor: "#4CAF50",
    paddingHorizontal: 24,
    paddingVertical: 14,
  },
  buttonText: { color: "#FFFFFF", fontSize: 16, fontWeight: "600" },
});
