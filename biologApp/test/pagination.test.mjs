import assert from "node:assert/strict";
import test from "node:test";
import { loadTypeScript } from "./helpers/load-typescript.mjs";
import { createHookHarness, deferred, findNode as find, flush } from "./helpers/render-hooks.mjs";

async function screen(path) {
  const harness = createHookHarness();
  const requests = [];
  const sessionInvalidations = [];
  const fetchIdentificationOpinions = (...args) => {
    const request = { ...deferred(), args };
    requests.push(request);
    return request.promise;
  };
  const jsx = (type, props) => ({ type, props });
  const native = { StyleSheet: { create: (styles) => styles },
    ActivityIndicator: "ActivityIndicator", FlatList: "FlatList", Pressable: "Pressable",
    Image: "Image", Text: "Text", View: "View" };
  class ApiError extends Error { constructor(status) { super("HTTP error"); this.status = status; } }
  const known = {
    react: harness.react,
    "react/jsx-runtime": { jsx, jsxs: jsx, Fragment: "Fragment" },
    "react-native": native,
    "expo-router": { router: {}, useLocalSearchParams: () => ({ userId: "1" }),
      useFocusEffect: (callback) => harness.focus.push(callback) },
    "react-native-safe-area-context": { useSafeAreaInsets: () => ({ top: 0, bottom: 0 }), SafeAreaView: "SafeAreaView" },
    "@/api/client": { ApiError },
    "@/api/observations": { fetchIdentificationOpinions },
    "@/api/useApiClient": { OPTIONAL_AUTHENTICATION_APIS: {},
      useApiClient: () => ({ requestOptionalAuth: (_api, request) => request("test-token") }) },
    "@/features/auth/contexts/AuthContext": { useAuth: () => ({ accessToken: "test-token",
      user: { id: 1 }, isAuthenticated: true, isLoading: false,
      invalidateSession: async () => sessionInvalidations.push(true) }) },
    "@/utils/routeParams": { firstRouteParameter: (value) => value },
  };
  const imports = new Proxy(known, { has: () => true,
    get: (target, name) => target[name] ?? {} });
  const module = await loadTypeScript(new URL(path, import.meta.url), { imports });
  const render = () => harness.render(module.default);
  render();
  const cleanup = harness.focus[0]();
  requests[0].resolve({ entries: [{ opinionId: "initial" }], nextCursor: "page-2" });
  await flush();
  const list = () => find(render(), (node) => node.type === "FlatList");
  const more = () => find(list().props.ListFooterComponent,
    (node) => node.type === "Pressable" && typeof node.props.onPress === "function");
  return { requests, list, more, cleanup, sessionInvalidations, ApiError };
}

for (const path of ["../src/app/identification-opinions.tsx",
  "../src/app/users/[userId]/identification-opinions.tsx"]) {
  test(`${path}: 같은 렌더의 더보기 중복 호출은 한 요청만 보낸다`, async () => {
    const ui = await screen(path);
    const onPress = ui.more().props.onPress;
    onPress();
    onPress();
    assert.equal(ui.requests.length, 2);
    ui.requests[1].resolve({ entries: [{ opinionId: "next" }], nextCursor: null });
    await flush();
    assert.deepEqual(Array.from(ui.list().props.data, (entry) => entry.opinionId), ["initial", "next"]);
  });

  test(`${path}: 새로고침 이후 이전 페이지 응답을 목록에 합치지 않는다`, async () => {
    const ui = await screen(path);
    ui.more().props.onPress();
    ui.list().props.onRefresh();
    ui.requests[2].resolve({ entries: [{ opinionId: "fresh" }], nextCursor: null });
    await flush();
    ui.requests[1].resolve({ entries: [{ opinionId: "stale" }], nextCursor: "stale-cursor" });
    await flush();
    assert.deepEqual(Array.from(ui.list().props.data, (entry) => entry.opinionId), ["fresh"]);
  });

  test(`${path}: 화면 이탈 이후 이전 요청 오류로 상태나 세션을 바꾸지 않는다`, async () => {
    const ui = await screen(path);
    ui.more().props.onPress();
    ui.cleanup();
    ui.requests[1].reject(new ui.ApiError(401));
    await flush();
    assert.equal(ui.sessionInvalidations.length, 0);
    assert.deepEqual(Array.from(ui.list().props.data, (entry) => entry.opinionId), ["initial"]);
  });
}
