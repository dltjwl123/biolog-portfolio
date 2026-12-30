import * as AppleAuthentication from "expo-apple-authentication";
import { Platform } from "react-native";

import { createAppleLoginChallenge } from "@/api/auth";

export type AppleCredential = { idToken: string; nonce: string; authorizationCode: string };

export async function requestAppleCredential(): Promise<AppleCredential | null> {
  if (Platform.OS !== "ios" || !(await AppleAuthentication.isAvailableAsync())) {
    throw new Error("이 기기에서는 Apple 로그인을 사용할 수 없습니다.");
  }

  const nonce: string = await createAppleLoginChallenge();
  try {
    const credential: AppleAuthentication.AppleAuthenticationCredential =
      await AppleAuthentication.signInAsync({ nonce });
    if (!credential.identityToken || !credential.authorizationCode) {
      throw new Error("Apple 인증 정보를 받지 못했습니다.");
    }
    return { idToken: credential.identityToken, nonce, authorizationCode: credential.authorizationCode };
  } catch (error: unknown) {
    if (
      typeof error === "object" && error !== null && "code" in error &&
      error.code === "ERR_REQUEST_CANCELED"
    ) {
      return null;
    }
    throw error;
  }
}
