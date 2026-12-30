import {
  GoogleOneTapSignIn,
  isCancelledResponse,
  isNoSavedCredentialFoundResponse,
  isSuccessResponse,
  type OneTapResponse,
} from "react-native-nitro-google-signin";

import { ApiError } from "@/api/client";
import googleSignInConfig from "@/features/auth/googleSignInConfig.json";

let configured = false;

function logGoogleAuthStage(stage: string, response?: OneTapResponse): void {
  if (__DEV__) {
    console.info(`[Google Auth] ${stage}`, response?.type ?? "");
  }
}

function ensureConfigured(): void {
  if (configured) {
    return;
  }

  const webClientId: string | undefined =
    process.env.EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID?.trim();
  if (!webClientId) {
    throw new ApiError(
      "Google 로그인에 실패했습니다. 잠시 후 다시 시도해주세요.",
      undefined,
      "configuration",
    );
  }

  GoogleOneTapSignIn.configure({
    webClientId,
    iosClientId: googleSignInConfig.iosClientId,
    offlineAccess: false,
  });
  configured = true;
}

export async function requestGoogleIdToken(): Promise<string | null> {
  logGoogleAuthStage("configure");
  ensureConfigured();
  logGoogleAuthStage("check-play-services");
  await GoogleOneTapSignIn.checkPlayServices();
  logGoogleAuthStage("sign-in");
  let response: OneTapResponse = await GoogleOneTapSignIn.signIn();
  logGoogleAuthStage("sign-in-result", response);

  if (isNoSavedCredentialFoundResponse(response)) {
    response = await GoogleOneTapSignIn.createAccount();
    logGoogleAuthStage("create-account-result", response);
  }
  if (isNoSavedCredentialFoundResponse(response)) {
    response = await GoogleOneTapSignIn.presentExplicitSignIn();
    logGoogleAuthStage("explicit-sign-in-result", response);
  }
  if (isCancelledResponse(response)) {
    return null;
  }
  if (!isSuccessResponse(response) || !response.data.idToken?.trim()) {
    throw new ApiError(
      "Google 로그인에 실패했습니다. 잠시 후 다시 시도해주세요.",
      undefined,
      "invalid-response",
    );
  }
  return response.data.idToken;
}

export async function signOutGoogle(): Promise<void> {
  await GoogleOneTapSignIn.signOut();
}
