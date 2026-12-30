import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { createRequire } from "node:module";
import test from "node:test";
import { runInNewContext } from "node:vm";

const require = createRequire(import.meta.url);
const ts = require("typescript");

function loadSource(relativePath, modules) {
  const source = readFileSync(new URL(relativePath, import.meta.url), "utf8");
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      jsx: ts.JsxEmit.ReactJSX,
      esModuleInterop: true,
    },
  });
  const exports = {};
  runInNewContext(outputText, {
    exports,
    require(name) {
      assert.ok(name in modules, `Unexpected import: ${name}`);
      return modules[name];
    },
  });
  return exports;
}

function hooks() {
  const slots = [];
  let cursor = 0;
  let effect;
  return {
    render(component) {
      cursor = 0;
      return component();
    },
    setup() {
      return effect();
    },
    react: {
      useRef(value) {
        const index = cursor++;
        return (slots[index] ??= { current: value });
      },
      useState(initial) {
        const index = cursor++;
        if (!(index in slots)) {
          slots[index] = typeof initial === "function" ? initial() : initial;
        }
        return [slots[index], (value) => { slots[index] = value; }];
      },
      useEffect(callback) { effect = callback; },
      useCallback(callback) { return callback; },
    },
  };
}

for (const platform of ["ios", "android"]) {
  test(`${platform}: 인증 성공 결과를 중복 이동 없이 처리한다`, async () => {
    const runtime = hooks();
    const routes = [];
    let releases = 0;
    let clears = 0;
    const { useKakaoAuthFlow } = loadSource(
      "../src/features/auth/hooks/useKakaoAuthFlow.ts",
      {
        react: runtime.react,
        "react-native": { Platform: { OS: platform } },
        "expo-router": { router: { replace: (route) => routes.push(route) } },
        "@/api/client": { ApiError: class extends Error {} },
        "@/features/auth/services/kakaoCallback": { KakaoCallbackError: class extends Error {} },
        "@/features/auth/services/kakaoAuth": {
          beginKakaoAuth() {},
          clearPendingKakaoAuth() { clears++; },
          requestKakaoLoginTicket: async () => "test-ticket",
        },
      },
    );
    const flow = runtime.render(() =>
      useKakaoAuthFlow("signup", () => () => { releases++; }),
    );
    runtime.setup();
    await flow.start();
    assert.equal(routes.length, platform === "ios" ? 1 : 0);
    if (platform === "ios") {
      assert.equal(routes[0].pathname, "/auth/kakao");
      assert.equal(routes[0].params.ticket, "test-ticket");
    }
    assert.equal(clears, 0);
    assert.equal(releases, 1);
  });
}

for (const registrationRequired of [true, false]) {
  test(`콜백 효과 재실행: 티켓은 한 번 교환하고 ${registrationRequired ? "회원가입" : "로그인"}을 완료한다`, async () => {
    const runtime = hooks();
    let resolveResponse;
    const response = new Promise((resolve) => { resolveResponse = resolve; });
    let resolveSession;
    const session = new Promise((resolve) => { resolveSession = resolve; });
    let exchanges = 0;
    let registrations = 0;
    let sessions = 0;
    const destinations = [];
    const { default: screen } = loadSource("../src/app/auth/kakao.tsx", {
      react: runtime.react,
      "react/jsx-runtime": { jsx() {}, jsxs() {} },
      "expo-router": { useLocalSearchParams: () => ({ ticket: "test-ticket" }) },
      "react-native": { StyleSheet: { create: (styles) => styles } },
      "react-native-safe-area-context": {},
      "@/api/auth": { kakaoLogin() { exchanges++; return response; } },
      "@/api/client": { ApiError: class extends Error {} },
      "@/features/auth/contexts/AuthContext": {
        useAuth: () => ({ establishSession: async () => { sessions++; await session; } }),
      },
      "@/features/auth/contexts/RegistrationDraftContext": {
        useRegistrationDraft: () => ({
          setKakaoRegistrationToken: (token) => {
            assert.equal(token, "test-registration-token");
            registrations++;
          },
        }),
      },
      "@/features/auth/navigation": {
        completeAuthentication: (destination) => destinations.push(destination),
        replaceCallbackWithProfileCompletion: (destination) => destinations.push(destination),
      },
      "@/features/auth/services/kakaoAuth": {
        getPendingKakaoAuth: () => ({ mode: "signup", returnTo: "profile" }),
        clearPendingKakaoAuth() {},
      },
    });
    runtime.render(screen);
    const cleanup = runtime.setup();
    cleanup();
    // Strict Mode / provider re-render cleans up and recreates the effect
    // while the one-time ticket exchange is still pending.
    runtime.render(screen);
    const secondCleanup = runtime.setup();
    resolveResponse({
      registrationRequired,
      registrationToken: "test-registration-token",
      accessToken: "test-session-token",
      user: {},
    });
    await new Promise((resolve) => setImmediate(resolve));
    if (!registrationRequired) {
      // A provider update while SecureStore/session setup is pending must
      // not repeat either the ticket exchange or the session setup.
      secondCleanup();
      runtime.render(screen);
      runtime.setup();
      resolveSession();
      await new Promise((resolve) => setImmediate(resolve));
    }
    assert.equal(exchanges, 1);
    assert.equal(registrations, registrationRequired ? 1 : 0);
    assert.equal(sessions, registrationRequired ? 0 : 1);
    assert.deepEqual(destinations, ["profile"]);
  });
}
