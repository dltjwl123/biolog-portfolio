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


for (const outcome of ["cancel", "registration", "session", "failure"]) {
  test(`Apple 인증: ${outcome}`, async () => {
    const runtime = hooks();
    let releases = 0;
    let exchanges = 0;
    const registrations = [];
    const sessions = [];
    const routes = [];
    const { useAppleAuthFlow } = loadSource("../src/features/auth/hooks/useAppleAuthFlow.ts", {
      react: runtime.react,
      "@/api/client": { ApiError: class extends Error {} },
      "@/api/auth": {
        appleLogin: async (idToken, nonce, authorizationCode) => {
          exchanges++;
          assert.equal(idToken, "test-identity");
          assert.equal(nonce, "test-nonce");
          assert.equal(authorizationCode, "test-code");
          if (outcome === "failure") throw new Error("backend failure");
          return outcome === "registration"
            ? { registrationRequired: true, registrationToken: "test-registration" }
            : { registrationRequired: false, accessToken: "test-session", refreshToken: "test-refresh", user: { id: 1 } };
        },
      },
      "@/features/auth/services/appleAuth": {
        requestAppleCredential: async () => outcome === "cancel" ? null : {
          idToken: "test-identity", nonce: "test-nonce", authorizationCode: "test-code",
        },
      },
      "@/features/auth/contexts/AuthContext": {
        useAuth: () => ({ establishSession: async (session) => sessions.push(session) }),
      },
      "@/features/auth/contexts/RegistrationDraftContext": {
        useRegistrationDraft: () => ({ setAppleRegistrationToken: (value) => registrations.push(value) }),
      },
      "@/features/auth/navigation": {
        completeAuthentication: (destination) => routes.push(["session", destination]),
        continueProfileCompletion: (destination) => routes.push(["registration", destination]),
      },
    });
    const TestComponent = () => useAppleAuthFlow("login", () => () => { releases++; }, "profile");
    const flow = runtime.render(TestComponent);
    runtime.setup();
    await flow.start();
    const state = runtime.render(TestComponent);
    assert.equal(state.isLoading, false);
    assert.equal(releases, 1);
    assert.equal(exchanges, outcome === "cancel" ? 0 : 1);
    assert.equal(registrations.length, outcome === "registration" ? 1 : 0);
    assert.equal(sessions.length, outcome === "session" ? 1 : 0);
    if (outcome === "session") {
      assert.equal(sessions[0].accessToken, "test-session");
      assert.equal(sessions[0].refreshToken, "test-refresh");
    }
    assert.equal(routes.length, ["registration", "session"].includes(outcome) ? 1 : 0);
    if (routes.length) assert.equal(routes[0][1], "profile");
    assert.equal(Boolean(state.error), outcome === "failure");
  });
}

test("Apple 로그인 창 취소는 오류 없이 반환한다", async () => {
  const { requestAppleCredential } = loadSource("../src/features/auth/services/appleAuth.ts", {
    "react-native": { Platform: { OS: "ios" } },
    "@/api/auth": { createAppleLoginChallenge: async () => "test-nonce" },
    "expo-apple-authentication": {
      isAvailableAsync: async () => true,
      signInAsync: async ({ nonce }) => {
        assert.equal(nonce, "test-nonce");
        throw { code: "ERR_REQUEST_CANCELED" };
      },
    },
  });
  assert.equal(await requestAppleCredential(), null);
});

test("Android에서는 Apple 인증이나 서버 요청을 실행하지 않는다", async () => {
  const unexpectedCall = () => assert.fail("Apple 인증을 호출하면 안 됩니다.");
  const { requestAppleCredential } = loadSource("../src/features/auth/services/appleAuth.ts", {
    "react-native": { Platform: { OS: "android" } },
    "@/api/auth": { createAppleLoginChallenge: unexpectedCall },
    "expo-apple-authentication": {
      isAvailableAsync: unexpectedCall,
      signInAsync: unexpectedCall,
    },
  });
  await assert.rejects(requestAppleCredential(), /Apple 로그인을 사용할 수 없습니다/);
});

for (const authorizationCode of [null, "", "test-code"]) {
  test(`Apple 인증 코드 수신 검증: ${authorizationCode}`, async () => {
    const { requestAppleCredential } = loadSource("../src/features/auth/services/appleAuth.ts", {
      "react-native": { Platform: { OS: "ios" } },
      "@/api/auth": { createAppleLoginChallenge: async () => "test-nonce" },
      "expo-apple-authentication": {
        isAvailableAsync: async () => true,
        signInAsync: async () => ({ identityToken: "test-identity", authorizationCode }),
      },
    });
    if (authorizationCode) {
      const credential = await requestAppleCredential();
      assert.equal(credential.authorizationCode, authorizationCode);
    } else {
      await assert.rejects(requestAppleCredential(), /Apple 인증 정보를 받지 못했습니다/);
    }
  });
}
