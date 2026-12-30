import assert from "node:assert/strict";
import test from "node:test";
import { loadTypeScript } from "./helpers/load-typescript.mjs";
import { deferred } from "./helpers/render-hooks.mjs";

async function setup({ stage, permission = "enabled", native, globals = {} } = {}) {
  const calls = [];
  let stored = "ExponentPushToken[old-test]";
  const module = await loadTypeScript(new URL("../src/features/notifications/services/pushTokenRegistration.ts", import.meta.url), {
    globals,
    imports: {
      "expo-constants": { __esModule: true, default: { easConfig: { projectId: "test-project" } } },
      "react-native": { Platform: { OS: "ios" } },
      "expo-notifications": {
        getDevicePushTokenAsync: async () => {
          calls.push("device");
          if (stage === "device") throw new Error("sensitive-native-data");
          return native ? native.promise : { type: "ios", data: "test-native" };
        },
        getExpoPushTokenAsync: async (options) => {
          calls.push("expo");
          assert.equal(options.devicePushToken.type, "ios");
          if (stage === "expo") throw new Error("sensitive-expo-data");
          return { data: "ExponentPushToken[new-test]" };
        },
      },
      "expo-secure-store": {
        getItemAsync: async () => stored,
        setItemAsync: async (_key, value) => { calls.push("store"); stored = value; },
        deleteItemAsync: async () => { stored = null; },
      },
      "@/api/notifications": {
        registerPushToken: async (_access, body) => {
          calls.push("server");
          assert.equal(body.platform, "IOS");
          assert.equal(body.previousExpoPushToken, "ExponentPushToken[old-test]");
          if (stage === "server") throw new Error("sensitive-server-data");
        },
        unregisterPushToken: async () => { calls.push("unregister"); },
      },
      "@/features/notifications/services/notificationPermissions": {
        getNotificationPermissionState: async () => permission,
      },
    },
  });
  return { ...module, calls, stored: () => stored };
}

test("iOS 기기 → Expo → 서버 등록이 완료된 뒤에만 토큰을 저장한다", async () => {
  const api = await setup();
  await api.registerCurrentPushToken("session");
  assert.deepEqual(api.calls, ["device", "expo", "server", "store"]);
});
for (const stage of ["device", "expo", "server"]) {
  test(`${stage} 실패 시 내부 단계와 원문을 숨기고 기존 토큰을 보존한다`, async () => {
    const api = await setup({ stage });
    await assert.rejects(api.registerCurrentPushToken("session"), (error) => {
      assert.equal(error.stage, stage);
      assert.doesNotMatch(api.getPushRegistrationErrorMessage(error), /sensitive|기기 등록|서버 등록|알림 서비스 등록/);
      return true;
    });
    assert.equal(api.stored(), "ExponentPushToken[old-test]");
    assert.ok(!api.calls.includes("store"));
  });
}
test("권한이 없으면 발급을 생략하고 동기화 시 기존 등록을 해제한다", async () => {
  const api = await setup({ permission: "blocked" });
  await api.registerCurrentPushToken("session");
  assert.deepEqual(api.calls, []);
  await api.synchronizeCurrentPushToken("session");
  assert.deepEqual(api.calls, ["unregister"]);
  assert.equal(api.stored(), null);
});
test("동시 등록 요청은 같은 세션에서 한 번만 서버에 전달한다", async () => {
  const native = deferred();
  const api = await setup({ native });
  const first = api.registerCurrentPushToken("session");
  const second = api.registerCurrentPushToken("session");
  native.resolve({ type: "ios", data: "test-native" });
  await Promise.all([first, second]);
  assert.deepEqual(api.calls, ["device", "expo", "server", "store"]);
});

test("기기 발급이 멈춰도 시간 초과로 해제되고 늦은 결과는 서버에 등록하지 않는다", async () => {
  const native = deferred();
  let expire;
  const api = await setup({ native, globals: {
    setTimeout: (callback) => { expire = callback; return 1; },
    clearTimeout: () => {},
  } });
  const pending = api.registerCurrentPushToken("session");
  await new Promise((resolve) => setImmediate(resolve));
  expire();
  await assert.rejects(pending, (error) => error.stage === "device");
  native.resolve({ type: "ios", data: "test-late" });
  await new Promise((resolve) => setImmediate(resolve));
  assert.deepEqual(api.calls, ["device"]);
  await api.registerCurrentPushToken("session");
  assert.deepEqual(api.calls, ["device", "device", "expo", "server", "store"]);
});
