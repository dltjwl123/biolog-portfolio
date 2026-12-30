import * as Linking from "expo-linking";
import * as WebBrowser from "expo-web-browser";

import { getApiUrl } from "@/api/client";
import type { AuthenticationReturnTo } from "@/features/auth/navigation";
import { parseKakaoCallback } from "@/features/auth/services/kakaoCallback";

const KAKAO_CALLBACK_URL = Linking.createURL("auth/kakao", {
  scheme: "biologdemo",
});

export type KakaoAuthMode = "login" | "signup";

export interface PendingKakaoAuth {
  mode: KakaoAuthMode;
  returnTo?: AuthenticationReturnTo;
}

let pendingKakaoAuth: PendingKakaoAuth | null = null;

export function beginKakaoAuth(
  mode: KakaoAuthMode,
  returnTo?: AuthenticationReturnTo,
): void {
  pendingKakaoAuth = { mode, returnTo };
}

export function getPendingKakaoAuth(): PendingKakaoAuth | null {
  return pendingKakaoAuth;
}

export function clearPendingKakaoAuth(): void {
  pendingKakaoAuth = null;
}

export async function requestKakaoLoginTicket(): Promise<string | null> {
  const result = await WebBrowser.openAuthSessionAsync(
    getApiUrl("/api/auth/kakao/start"),
    KAKAO_CALLBACK_URL,
  );

  if (result.type !== "success") {
    return null;
  }
  return parseKakaoCallback(result.url);
}
