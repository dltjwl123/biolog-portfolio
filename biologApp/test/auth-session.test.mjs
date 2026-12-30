import assert from "node:assert/strict";
import test from "node:test";
import { loadTypeScript } from "./helpers/load-typescript.mjs";
import { createHookHarness, deferred, flush } from "./helpers/render-hooks.mjs";

class ApiError extends Error {
  constructor(status) { super("Synthetic HTTP error"); this.status = status; }
}

async function provider({ currentUser = async () => ({ id: 1 }), storage = {}, refreshSession = async () => { throw new ApiError(401); } } = {}) {
  const hooks = createHookHarness();
  let storedRefresh = null;
  let recovery = null;
  const calls = [];
  const store = {
    getItemAsync: async (key) => storage.getItemAsync ? storage.getItemAsync(key) : storedRefresh,
    setItemAsync: async (key, token) => {
      if (storage.setItemAsync) await storage.setItemAsync(key, token);
      calls.push(["set", JSON.parse(token).accessToken]); storedRefresh = token;
    },
    deleteItemAsync: async (key) => {
      if (storage.deleteItemAsync) await storage.deleteItemAsync(key);
      calls.push(["delete"]); storedRefresh = null;
    },
  };
  const module = await loadTypeScript(new URL("../src/features/auth/contexts/AuthContext.tsx", import.meta.url), {
    imports: {
      react: { ...hooks.react, createContext: () => ({ Provider: "AuthProvider" }) },
      "react/jsx-runtime": { jsx: (type, props) => ({ type, props }) },
      "expo-secure-store": store,
      "@/api/auth": { currentUser, refreshSession, revokeSession: async () => {} },
      "@/api/client": { ApiError, setAuthenticationRecovery: (handler) => { recovery = handler; return () => {}; } },
      "@/features/auth/services/googleAuth": { signOutGoogle: async () => {} },
      "@/features/auth/services/naverAuth": { signOutNaver: async () => {} },
      "@/features/notifications/services/pushTokenRegistration": { unregisterCurrentPushToken: async () => {} },
    },
  });
  return { hooks, calls, storedToken: () => storedRefresh ? JSON.parse(storedRefresh).accessToken : null, storedRefresh: () => storedRefresh,
    recover: (token) => recovery(token),
    value: () => hooks.render(() => module.AuthProvider({ children: null })).props.value };
}

const session = (token, id) => ({ accessToken: token, refreshToken: `refresh-${token}`, user: { id } });

test("이전 토큰에 대한 세션 해제는 새 로그인과 저장 토큰을 보존한다", async () => {
  const ui = await provider();
  await ui.value().establishSession(session("session-a", 1));
  await ui.value().establishSession(session("session-b", 2));
  await ui.value().invalidateSession("session-a");
  assert.equal(ui.value().accessToken, "session-b");
  assert.equal(ui.value().user.id, 2);
  assert.equal(ui.storedToken(), "session-b");
  assert.equal(ui.calls.filter(([operation]) => operation === "delete").length, 0);
});

test("토큰 삭제가 늦어져도 새 로그인 저장은 삭제 이후에 실행된다", async () => {
  const deletion = deferred();
  const operations = [];
  const ui = await provider({ storage: {
    deleteItemAsync: async () => { operations.push("delete-start"); await deletion.promise; operations.push("delete-end"); },
    setItemAsync: async (_key, token) => operations.push(`set:${JSON.parse(token).accessToken}`),
  } });
  await ui.value().establishSession(session("session-a", 1));
  const invalidation = ui.value().invalidateSession();
  const establishment = ui.value().establishSession(session("session-b", 2));
  await flush();
  assert.deepEqual(operations, ["set:session-a", "delete-start"]);
  deletion.resolve();
  await Promise.all([invalidation, establishment]);
  assert.deepEqual(operations, ["set:session-a", "delete-start", "delete-end", "set:session-b"]);
  assert.equal(ui.value().accessToken, "session-b");
});

test("앱 시작 시 이전 세션 복원 응답은 이후의 로그인을 덮어쓰지 않는다", async () => {
  const restoration = deferred();
  const ui = await provider({ currentUser: () => restoration.promise,
    storage: { getItemAsync: async () => JSON.stringify({ accessToken: "restored-session", refreshToken: "restored-refresh" }) } });
  ui.value();
  ui.hooks.effects[0]();
  await flush();
  await ui.value().establishSession(session("session-b", 2));
  restoration.resolve({ id: 1 });
  await flush();
  assert.equal(ui.value().accessToken, "session-b");
  assert.equal(ui.value().user.id, 2);
});

test("새 로그인 확인 중 이전 세션의 401은 새 로그인 작업을 취소하지 않는다", async () => {
  const login = deferred();
  const ui = await provider({ currentUser: () => login.promise });
  await ui.value().establishSession(session("session-a", 1));
  const pending = ui.value().establishSession({ accessToken: "session-b", refreshToken: "refresh-session-b" });
  await ui.value().invalidateSession("session-a");
  login.resolve({ id: 2 });
  await pending;
  assert.equal(ui.value().accessToken, "session-b");
});

test("선택적 인증 API의 늦은 401은 이전 토큰만 해제 대상으로 지정한다", async () => {
  const ui = await provider();
  await ui.value().establishSession(session("session-a", 1));
  const module = await loadTypeScript(new URL("../src/api/useApiClient.ts", import.meta.url), {
    imports: {
      react: { useCallback: (callback) => callback, useMemo: (callback) => callback() },
      "@/api/client": { ApiError },
      "@/features/auth/contexts/AuthContext": { useAuth: ui.value },
    },
  });
  const request = deferred();
  const tokens = [];
  const pending = module.useApiClient().requestOptionalAuth("observation-detail", (token) => {
    tokens.push(token);
    return token ? request.promise : Promise.resolve("public-response");
  });
  await ui.value().establishSession(session("session-b", 2));
  request.reject(new ApiError(401));
  assert.equal(await pending, "public-response");
  assert.deepEqual(tokens, ["session-a", undefined]);
  assert.equal(ui.value().accessToken, "session-b");
});


test("동시에 만료된 요청은 한 번만 갱신하고 새 토큰 쌍을 저장한다", async () => {
  const pending = deferred();
  let rotations = 0;
  const ui = await provider({ refreshSession: async () => { rotations++; return pending.promise; } });
  await ui.value().establishSession({ accessToken: "old", refreshToken: "refresh-old", user: { id: 1 } });
  ui.value(); ui.hooks.effects[1]();
  const first = ui.recover("old");
  const second = ui.recover("old");
  pending.resolve({ accessToken: "new", refreshToken: "refresh-new", user: { id: 1 } });
  assert.deepEqual(await Promise.all([first, second]), ["new", "new"]);
  assert.equal(rotations, 1);
  assert.equal(ui.value().accessToken, "new");
  assert.deepEqual(JSON.parse(ui.storedRefresh()), { accessToken: "new", refreshToken: "refresh-new" });
  assert.equal(await ui.recover("old"), "new");
  assert.equal(rotations, 1);
});

test("갱신의 네트워크 실패는 로그인 정보와 리프레시를 보존한다", async () => {
  const ui = await provider({ refreshSession: async () => { throw new Error("offline"); } });
  await ui.value().establishSession({ accessToken: "old", refreshToken: "refresh-old", user: { id: 1 } });
  ui.value(); ui.hooks.effects[1]();
  await assert.rejects(ui.recover("old"), /offline/);
  assert.equal(ui.value().accessToken, "old");
  assert.equal(JSON.parse(ui.storedRefresh()).refreshToken, "refresh-old");
});

test("폐기된 리프레시는 저장된 토큰 쌍을 지우고 로그인 상태를 해제한다", async () => {
  const ui = await provider();
  await ui.value().establishSession({ accessToken: "old", refreshToken: "refresh-old", user: { id: 1 } });
  ui.value(); ui.hooks.effects[1]();
  assert.equal(await ui.recover("old"), null);
  assert.equal(ui.value().accessToken, null);
  assert.equal(ui.storedRefresh(), null);
});

test("이전 세션의 늦은 갱신은 새 로그인 상태를 덮어쓰지 않는다", async () => {
  const pending = deferred();
  const ui = await provider({ refreshSession: () => pending.promise });
  await ui.value().establishSession({ accessToken: "old", refreshToken: "refresh-old", user: { id: 1 } });
  ui.value(); ui.hooks.effects[1]();
  const recovery = ui.recover("old");
  await ui.value().establishSession({ accessToken: "other", refreshToken: "refresh-other", user: { id: 2 } });
  pending.resolve({ accessToken: "late", refreshToken: "refresh-late", user: { id: 1 } });
  assert.equal(await recovery, null);
  assert.equal(ui.value().accessToken, "other");
});


test("이전 계정 요청을 새 계정의 토큰으로 재시도하지 않는다", async () => {
  const ui = await provider();
  await ui.value().establishSession({ accessToken: "account-a", refreshToken: "refresh-a", user: { id: 1 } });
  ui.value(); ui.hooks.effects[1]();
  await ui.value().establishSession({ accessToken: "account-b", refreshToken: "refresh-b", user: { id: 2 } });
  assert.equal(await ui.recover("account-a"), null);
  assert.equal(ui.value().accessToken, "account-b");
});


test("리프레시가 빠진 저장 데이터나 로그인 응답으로 인증 상태를 만들지 않는다", async () => {
  let requests = 0;
  const ui = await provider({ currentUser: async () => { requests++; return { id: 1 }; }, storage: {
    getItemAsync: async () => JSON.stringify({ accessToken: "access-only" }),
  } });
  ui.value(); ui.hooks.effects[0](); await flush();
  assert.equal(requests, 0);
  assert.equal(ui.value().isAuthenticated, false);
  await assert.rejects(ui.value().establishSession({ accessToken: "access-only", user: { id: 1 } }), /토큰 쌍/);
});


test("잘못된 저장 데이터의 늦은 복원은 새 로그인 토큰 쌍을 삭제하지 않는다", async () => {
  const restoration = deferred();
  const ui = await provider({ storage: { getItemAsync: async () => restoration.promise } });
  ui.value(); ui.hooks.effects[0](); await flush();
  const login = ui.value().establishSession(session("new-account", 2));
  restoration.resolve(JSON.stringify({ accessToken: "access-only" }));
  await login; await flush();
  assert.equal(ui.value().accessToken, "new-account");
  assert.equal(JSON.parse(ui.storedRefresh()).refreshToken, "refresh-new-account");
  assert.equal(ui.calls.filter(([operation]) => operation === "delete").length, 0);
});
