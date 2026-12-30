import assert from "node:assert/strict";
import test from "node:test";
import { loadTypeScript } from "./helpers/load-typescript.mjs";
import { createHookHarness, flush } from "./helpers/render-hooks.mjs";

const user = { id: 1, email: null, nickname: "테스트사용자", description: "", profilePhotoUrl: null,
  joinedAt: "2026-10-01T00:00:00Z", isActivityInvisible: false };
const response = { registrationRequired: false, registrationToken: null, accessToken: "synthetic-access",
  refreshToken: "synthetic-refresh", expiresInSeconds: 900, refreshExpiresAt: "2026-11-01T00:00:00Z", tokenType: "Bearer", user };

test("모든 소셜 로그인 응답에서 리프레시와 만료 정보를 보존한다", async () => {
  const module = await loadTypeScript(new URL("../src/api/auth.ts", import.meta.url), {
    imports: { "@/api/client": { ApiError: class ApiError extends Error {}, apiRequest: async () => response } },
  });
  for (const login of [module.googleLogin, module.naverLogin, module.kakaoLogin, module.appleLogin]) {
    const result = await login("synthetic-provider-credential", "synthetic-nonce", "synthetic-code");
    assert.equal(result.refreshToken, response.refreshToken);
    assert.equal(result.expiresInSeconds, 900);
    assert.equal(result.refreshExpiresAt, response.refreshExpiresAt);
  }
});

test("카카오 콜백은 액세스와 리프레시를 함께 로그인 세션에 전달한다", async () => {
  const hooks = createHookHarness();
  const sessions = [];
  const module = await loadTypeScript(new URL("../src/app/auth/kakao.tsx", import.meta.url), {
    imports: {
      react: hooks.react,
      "react/jsx-runtime": { jsx: (type, props) => ({ type, props }), jsxs: (type, props) => ({ type, props }) },
      "expo-router": { useLocalSearchParams: () => ({ ticket: "synthetic-ticket" }) },
      "react-native": { ActivityIndicator: "ActivityIndicator", Pressable: "Pressable", Text: "Text", View: "View", StyleSheet: { create: (styles) => styles } },
      "react-native-safe-area-context": { SafeAreaView: "SafeAreaView" },
      "@/api/auth": { kakaoLogin: async () => response },
      "@/api/client": { ApiError: class ApiError extends Error {} },
      "@/features/auth/contexts/AuthContext": { useAuth: () => ({ establishSession: async (session) => sessions.push(session) }) },
      "@/features/auth/contexts/RegistrationDraftContext": { useRegistrationDraft: () => ({ setKakaoRegistrationToken() {} }) },
      "@/features/auth/navigation": { completeAuthentication() {}, replaceCallbackWithProfileCompletion() {}, switchToLogin() {}, switchToSignup() {} },
      "@/features/auth/services/kakaoAuth": { clearPendingKakaoAuth() {}, getPendingKakaoAuth: () => null },
    },
  });
  hooks.render(() => module.default()); hooks.effects[0](); await flush();
  assert.equal(sessions.length, 1);
  assert.equal(sessions[0].accessToken, response.accessToken);
  assert.equal(sessions[0].refreshToken, response.refreshToken);
});


test("리프레시 정보가 없는 서버 로그인 응답은 거부한다", async () => {
  const { refreshToken, expiresInSeconds, refreshExpiresAt, ...oldResponse } = response;
  const module = await loadTypeScript(new URL("../src/api/auth.ts", import.meta.url), {
    imports: { "@/api/client": { ApiError: class ApiError extends Error {}, apiRequest: async () => oldResponse } },
  });
  for (const login of [module.googleLogin, module.naverLogin, module.kakaoLogin, module.appleLogin])
    await assert.rejects(login("synthetic-provider-credential", "synthetic-nonce", "synthetic-code"), /다시 로그인/);
});

test("Apple 신규 가입 응답은 로그인 세션 갱신 정보를 요구하지 않는다", async () => {
  const module = await loadTypeScript(new URL("../src/api/auth.ts", import.meta.url), {
    imports: { "@/api/client": { ApiError: class ApiError extends Error {},
      apiRequest: async () => ({ registrationRequired: true, registrationToken: "synthetic-registration" }) } },
  });
  const result = await module.appleLogin("synthetic-identity", "synthetic-nonce", "synthetic-code");
  assert.equal(result.registrationRequired, true);
  assert.equal(result.registrationToken, "synthetic-registration");
});
