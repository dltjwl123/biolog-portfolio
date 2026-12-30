import assert from "node:assert/strict";
import test from "node:test";
import { loadTypeScript } from "./helpers/load-typescript.mjs";
import { createHookHarness, deferred, findNode, flush } from "./helpers/render-hooks.mjs";

async function component(path, overrides = {}, globals = {}) {
  const hooks = createHookHarness();
  const jsx = (type, props) => ({ type, props });
  const known = {
    react: hooks.react,
    "react/jsx-runtime": { jsx, jsxs: jsx, Fragment: "Fragment" },
    "react-native": { Platform: { OS: "ios" }, StyleSheet: { create: (styles) => styles }, Animated: { View: "Animated.View" },
      View: "View", Text: "Text", FlatList: "FlatList", Pressable: "Pressable",
      ActivityIndicator: "ActivityIndicator", TextInput: "TextInput" },
    "expo-router": { router: {}, useLocalSearchParams: () => ({}),
      useFocusEffect: (callback) => hooks.focus.push(callback) },
    "react-native-safe-area-context": { useSafeAreaInsets: () => ({ top: 0, bottom: 0 }) },
    "@/api/client": { ApiError: class ApiError extends Error {} },
    "@/api/useApiClient": { OPTIONAL_AUTHENTICATION_APIS: {},
      useApiClient: () => ({ requestOptionalAuth: (_api, request) => request("test-token") }) },
    "@/features/auth/contexts/AuthContext": { useAuth: () => ({
      accessToken: "test-token", isAuthenticated: true }) },
    "@/features/auth/navigation": { useAuthenticationNavigation: () => ({ openProtectedRoute() {} }) },
    "@/features/map/hooks/useMapCardPosition": { useMapCardPosition: () => ({
      position: null, updatePosition() {} }) },
    "@/features/map/components/ObservationMarker": {
      ObservationMarker: "ObservationMarker", SELECTED_OBSERVATION_MARKER_HEIGHT: 48 },
    "@/features/notifications/services/notificationPermissions": {
      getNotificationPermissionState: async () => "enabled" },
    "@/utils/routeParams": { firstRouteParameter: (value) => value ?? null },
    ...overrides,
  };
  const imports = new Proxy(known, { has: () => true, get: (target, name) => target[name] ?? {} });
  const module = await loadTypeScript(new URL(path, import.meta.url), { imports, globals });
  return { hooks, module, render: (render) => hooks.render(render) };
}

for (const scenario of ["registered", "failed", "requestable", "blocked"]) {
  test(`알림 권한 확인과 기기 등록 중 동의 카드 표시: ${scenario}`, async () => {
    const permission = deferred();
    const registration = deferred();
    const ui = await component("../src/app/notifications.tsx", {
      "@/api/notifications": {
        fetchNotifications: async () => ({ notifications: [], unreadCount: 0 }),
      },
      "@/features/notifications/services/notificationPermissions": {
        getNotificationPermissionState: () => permission.promise,
      },
      "@/features/notifications/services/pushTokenRegistration": {
        registerCurrentPushToken: () => registration.promise,
        getPushRegistrationErrorMessage: () => "기기 등록 실패",
      },
    });
    const header = () => findNode(ui.render(ui.module.default), (node) => node.type === "FlatList").props.ListHeaderComponent;
    ui.render(ui.module.default);
    ui.hooks.focus[0]();
    await flush();
    assert.equal(header(), null);

    if (scenario === "requestable" || scenario === "blocked") {
      permission.resolve(scenario);
      await flush();
      assert.equal(header().props.permissionState, scenario);
      assert.equal(header().props.isUpdating, false);
      return;
    }

    permission.resolve("enabled");
    await flush();
    assert.equal(header(), null);

    if (scenario === "failed") registration.reject(new Error("기기 등록 실패"));
    else registration.resolve();
    await flush();
    if (scenario === "failed") {
      assert.equal(header().props.permissionState, "enabled");
      assert.equal(header().props.error, "기기 등록 실패");
      assert.equal(header().props.isUpdating, false);
    } else {
      assert.equal(header(), null);
    }
  });
}

for (const scenario of ["deleted", "live", "failed"]) {
  test(`이미 읽은 알림도 서버 상태를 확인한다: ${scenario}`, async () => {
    const response = deferred();
    const alerts = [];
    const routes = [];
    let calls = 0;
    const notification = { notificationId: "read", readAt: "2026-10-07", observationId: "old", opinionId: "old" };
    const ui = await component("../src/app/notifications.tsx", {
      "react-native": { StyleSheet: { create: (value) => value }, FlatList: "FlatList", Alert: { alert: (...args) => alerts.push(args) } },
      "expo-router": { router: { push: (route) => routes.push(route) }, useFocusEffect: (callback) => ui.hooks.focus.push(callback) },
      "@/api/notifications": {
        fetchNotifications: async () => ({ notifications: [notification], unreadCount: 0 }),
        markNotificationRead: () => { calls++; return response.promise; },
      },
    });
    ui.render(ui.module.default); ui.hooks.focus[0](); await flush();
    const list = findNode(ui.render(ui.module.default), (node) => node.type === "FlatList");
    list.props.renderItem({ item: notification }).props.onPress();
    assert.equal(calls, 1);
    assert.equal(routes.length, 0);
    if (scenario === "failed") response.reject(new Error("Internal server detail"));
    else response.resolve({ ...notification, observationId: "fresh-observation", opinionId: "fresh-opinion", actorDeleted: true, observationDeleted: scenario === "deleted", opinionDeleted: false });
    await flush();
    assert.equal(routes.length, scenario === "live" ? 1 : 0);
    if (scenario === "deleted") assert.equal(alerts[0][0], "삭제된 자료입니다");
    if (scenario === "failed") {
      const refreshed = findNode(ui.render(ui.module.default), (node) => node.type === "FlatList");
      assert.equal(refreshed.props.ListFooterComponent.props.children, "알림을 읽음 처리하지 못했습니다.");
    }
    if (scenario === "live") assert.equal(routes[0].params.observationId, "fresh-observation");
  });
}

test("로그인 전 푸시 클릭은 준비 후 확인하며 삭제 대상은 이동하지 않는다", async () => {
  let accessToken = null;
  let navigationKey = null;
  let listener;
  let calls = 0;
  const alerts = [];
  const routes = [];
  const response = deferred();
  const ui = await component("../src/features/notifications/components/PushNotificationManager.tsx", {
    "react-native": { Platform: { OS: "android" }, AppState: { addEventListener: () => ({ remove() {} }) }, Alert: { alert: (...args) => alerts.push(args) } },
    "expo-router": { useRouter: () => ({ push: (route) => routes.push(route) }), useRootNavigationState: () => ({ key: navigationKey }) },
    "expo-notifications": { setNotificationHandler() {}, getLastNotificationResponse: () => null, addNotificationResponseReceivedListener: (callback) => { listener = callback; return { remove() {} }; }, addPushTokenListener: () => ({ remove() {} }) },
    "@/features/auth/contexts/AuthContext": { useAuth: () => ({ accessToken }) },
    "@/features/notifications/services/pushTokenRegistration": { synchronizeCurrentPushToken: async () => {}, registerCurrentPushToken: async () => {} },
    "@/api/notifications": { markNotificationRead: () => { calls++; return response.promise; } },
  });
  ui.render(ui.module.PushNotificationManager); ui.hooks.effects.forEach((effect) => effect());
  const push = { notification: { request: { identifier: "push", content: { data: { type: "IDENTIFICATION_OPINION", notificationId: "12345678-1234-4234-8234-123456789abc" } } } }, actionIdentifier: "default" };
  listener(push); listener(push);
  assert.equal(calls, 0);
  accessToken = "test-token"; navigationKey = "ready";
  ui.render(ui.module.PushNotificationManager); ui.hooks.effects.forEach((effect) => effect());
  assert.equal(calls, 1);
  assert.equal(routes.length, 0);
  response.resolve({ observationId: "observation", opinionId: null, observationDeleted: false, opinionDeleted: true });
  await flush();
  assert.equal(routes.length, 0);
  assert.equal(alerts[0][0], "삭제된 자료입니다");
});

test("알림 목록은 중복 페이지 요청을 막고 새로고침 후 오래된 결과를 버린다", async () => {
  const requests = [];
  const ui = await component("../src/app/notifications.tsx", {
    "@/api/notifications": { fetchNotifications: () => {
      const request = deferred(); requests.push(request); return request.promise;
    } },
  });
  const render = () => ui.render(ui.module.default);
  render();
  ui.hooks.focus[0]();
  requests[0].resolve({ notifications: [{ notificationId: "initial" }], nextCursor: "next" });
  await flush();
  const list = () => findNode(render(), (node) => node.type === "FlatList");
  const loadMore = list().props.onEndReached;
  loadMore(); loadMore();
  assert.equal(requests.length, 2);
  list().props.onRefresh();
  requests[2].resolve({ notifications: [{ notificationId: "fresh" }], nextCursor: null });
  await flush();
  requests[1].resolve({ notifications: [{ notificationId: "stale" }], nextCursor: "old" });
  await flush();
  assert.deepEqual(Array.from(list().props.data, (entry) => entry.notificationId), ["fresh"]);
  assert.equal(list().props.refreshing, false);
});

test("모두 읽음은 중복 요청을 막고 이전 페이지 응답을 버린 뒤 전체 개수를 갱신한다", async () => {
  const requests = [];
  const readRequest = deferred();
  const singleReadRequest = deferred();
  let readCalls = 0;
  const ui = await component("../src/app/notifications.tsx", {
    "@/api/notifications": {
      fetchNotifications: () => {
        const request = deferred(); requests.push(request); return request.promise;
      },
      markAllNotificationsRead: () => { readCalls++; return readRequest.promise; },
      markNotificationRead: () => singleReadRequest.promise,
    },
  });
  const render = () => ui.render(ui.module.default);
  const list = () => findNode(render(), (node) => node.type === "FlatList");
  const button = () => findNode(render(), (node) => node.props?.accessibilityLabel === "알림 모두 읽음 처리");
  render();
  ui.hooks.focus[0]();
  requests[0].resolve({ notifications: [{ notificationId: "first", readAt: null }], nextCursor: "next", unreadCount: 25 });
  await flush();
  list().props.renderItem({ item: list().props.data[0] }).props.onPress();
  list().props.onEndReached();
  const press = button().props.onPress;
  press(); press();
  assert.equal(readCalls, 1);
  assert.equal(button().props.disabled, true);
  list().props.onRefresh();
  assert.equal(requests.length, 2);
  readRequest.resolve();
  await flush();
  assert.equal(list().props.data[0].readAt !== null, true);
  // A new notification arriving after the bulk operation must remain unread.
  requests[2].resolve({ notifications: [
    { notificationId: "new", readAt: null },
    { notificationId: "first", readAt: "2026-10-07T00:00:00Z" },
  ], nextCursor: "next", unreadCount: 1 });
  await flush();
  requests[1].resolve({ notifications: [{ notificationId: "stale", readAt: null }], nextCursor: null, unreadCount: 24 });
  singleReadRequest.resolve({ notificationId: "first", readAt: "2026-10-07T00:00:01Z" });
  await flush();
  assert.deepEqual(Array.from(list().props.data, (item) => item.notificationId), ["new", "first"]);
  assert.equal(button().props.disabled, false);
  list().props.onEndReached();
  requests[3].resolve({ notifications: [{ notificationId: "older", readAt: "2026-10-07T00:00:00Z" }], nextCursor: null, unreadCount: 1 });
  await flush();
  assert.equal(list().props.data[2].readAt !== null, true);
});

test("모두 읽음 실패는 미읽음 상태를 보존하고 재시도할 수 있다", async () => {
  const requests = [];
  const ui = await component("../src/app/notifications.tsx", {
    "@/api/notifications": {
      fetchNotifications: async () => ({ notifications: [{ notificationId: "first", readAt: null }], nextCursor: null, unreadCount: 1 }),
      markAllNotificationsRead: () => {
        const request = deferred(); requests.push(request); return request.promise;
      },
    },
  });
  const render = () => ui.render(ui.module.default);
  const button = () => findNode(render(), (node) => node.props?.accessibilityLabel === "알림 모두 읽음 처리");
  render(); ui.hooks.focus[0](); await flush();
  button().props.onPress();
  requests[0].reject(new Error("읽음 처리 실패")); await flush();
  const list = findNode(render(), (node) => node.type === "FlatList");
  assert.equal(list.props.data[0].readAt, null);
  assert.equal(list.props.ListFooterComponent.props.children, "알림을 모두 읽음 처리하지 못했습니다.");
  assert.equal(button().props.disabled, false);
  button().props.onPress();
  assert.equal(requests.length, 2);
  requests[1].resolve(); await flush();
});

test("모두 읽음 완료가 화면 이탈 뒤 도착하면 이전 목록을 변경하지 않는다", async () => {
  const readRequest = deferred();
  const ui = await component("../src/app/notifications.tsx", {
    "@/api/notifications": {
      fetchNotifications: async () => ({ notifications: [{ notificationId: "first", readAt: null }], nextCursor: null, unreadCount: 1 }),
      markAllNotificationsRead: () => readRequest.promise,
    },
  });
  const render = () => ui.render(ui.module.default);
  render(); const cleanup = ui.hooks.focus[0](); await flush();
  findNode(render(), (node) => node.props?.accessibilityLabel === "알림 모두 읽음 처리").props.onPress();
  cleanup(); readRequest.resolve(); await flush();
  assert.equal(findNode(render(), (node) => node.type === "FlatList").props.data[0].readAt, null);
});

test("모두 읽음 처리 중 화면에 재진입하면 완료 후 다시 조회한다", async () => {
  const readRequest = deferred();
  let fetchCalls = 0;
  const ui = await component("../src/app/notifications.tsx", {
    "@/api/notifications": {
      fetchNotifications: async () => {
        fetchCalls++;
        return { notifications: [{ notificationId: "first", readAt: fetchCalls === 1 ? null : "2026-10-07T00:00:00Z" }], nextCursor: null, unreadCount: fetchCalls === 1 ? 1 : 0 };
      },
      markAllNotificationsRead: () => readRequest.promise,
    },
  });
  const render = () => ui.render(ui.module.default);
  render(); const cleanup = ui.hooks.focus[0](); await flush();
  findNode(render(), (node) => node.props?.accessibilityLabel === "알림 모두 읽음 처리").props.onPress();
  cleanup(); render(); ui.hooks.focus[0]();
  assert.equal(fetchCalls, 1);
  readRequest.resolve(); await flush();
  assert.equal(fetchCalls, 2);
  assert.equal(findNode(render(), (node) => node.props?.accessibilityLabel === "알림 모두 읽음 처리").props.disabled, true);
});

test("커뮤니티 동정은 중복 더보기를 막고 관찰 전환 후 이전 응답을 버린다", async () => {
  const requests = [];
  const ui = await component("../src/features/community-identification/CommunityIdentificationSection.tsx", {
    "@/api/observations": { fetchCommunityIdentificationOpinions: () => {
      const request = deferred(); requests.push(request); return request.promise;
    } },
  });
  let observationId = "first-observation";
  const render = () => ui.render(() => ui.module.CommunityIdentificationSection({ observationId }));
  const response = (id, nextCursor) => ({ opinions: [{ opinionId: id }], nextCursor,
    totalOpinionCount: 1, speciesCount: 1, aggregates: [], myOpinion: null });
  render();
  const cleanup = ui.hooks.effects[1]();
  await flush();
  requests[0].resolve(response("initial", "next"));
  await flush();
  const more = findNode(render(), (node) => node.type === "Pressable"
    && node.props.children?.props?.children === "커뮤니티 의견 더보기");
  more.props.onPress(); more.props.onPress();
  assert.equal(requests.length, 2);
  cleanup();
  observationId = "second-observation";
  render();
  ui.hooks.effects[1]();
  await flush();
  requests[2].resolve(response("fresh", null));
  await flush();
  requests[1].resolve(response("stale", "old"));
  await flush();
  const tree = render();
  assert.ok(findNode(tree, (node) => node.props?.opinion?.opinionId === "fresh"));
  assert.equal(findNode(tree, (node) => node.props?.opinion?.opinionId === "stale"), null);
});

test("iOS 지도 초기화 후 위치 버튼을 켜고 카드 위치 갱신도 유지한다", async () => {
  let positionUpdates = 0;
  const ui = await component("../src/app/(tabs)/map.tsx", {
    "@mj-studio/react-native-naver-map": { NaverMapView: "NaverMapView" },
    "@/features/map/hooks/useMapCardPosition": { useMapCardPosition: () => ({
      position: null, updatePosition: () => { positionUpdates++; } }) },
  });
  const map = () => findNode(ui.render(ui.module.default), (node) => node.type === "NaverMapView");
  assert.equal(map().props.isShowLocationButton, false);
  map().props.onInitialized();
  assert.equal(map().props.isShowLocationButton, true);
  assert.equal(positionUpdates, 1);
  map().props.onInitialized();
  assert.equal(map().props.isShowLocationButton, true);
});

test("지도 카드는 카드 누르기로 관찰을 열고 다른 마커·지도 누르기로 선택을 바꾼다", async () => {
  const routes = [];
  const observations = [
    { type: "observation", observationId: "first", latitude: 37, longitude: 127, speciesName: "첫 식물" },
    { type: "observation", observationId: "second", latitude: 38, longitude: 128, speciesName: "둘째 식물" },
  ];
  const ui = await component("../src/app/(tabs)/map.tsx", {
    "@mj-studio/react-native-naver-map": { NaverMapView: "NaverMapView", NaverMapMarkerOverlay: "Marker" },
    "@/api/observations": {
      fetchMapObservations: async () => ({ markers: observations }),
      fetchObservationDetail: async () => ({}),
    },
    "expo-router": { router: { push: (route) => routes.push(route) },
      useLocalSearchParams: () => ({}), useFocusEffect: (callback) => ui.hooks.focus.push(callback) },
    "@/domain/speciesName": { shouldShowScientificName: () => false },
    "@/utils/dateTime": { formatLocalDate: () => "2026. 10. 09." },
    "@/features/map/hooks/useMapCardPosition": { useMapCardPosition: (_map, selection) => ({
      position: selection ? { observationId: selection.observationId } : null,
      translation: { getTranslateTransform: () => [{ translateX: 200 }, { translateY: 300 }] },
      updatePosition() {} }) },
  }, { setTimeout: (callback) => { callback(); return 1; }, clearTimeout() {} });
  const render = () => ui.render(ui.module.default);
  const map = () => findNode(render(), (node) => node.type === "NaverMapView");
  const marker = (latitude) => findNode(render(), (node) => node.type === "ObservationMarker"
    && node.props.observation.latitude === latitude);
  const card = () => findNode(render(), (node) => node.type === "Pressable"
    && node.props.accessibilityRole === "button");
  map().props.onCameraIdle({ zoom: 19, region: { latitude: 37, longitude: 127,
    latitudeDelta: 1, longitudeDelta: 1 } });
  render(); ui.hooks.effects[1](); await flush();
  marker(37).props.onTap(); await flush();
  assert.equal(card().props.accessibilityLabel, "첫 식물 관찰 보기");
  assert.equal(routes.length, 0);
  card().props.onPress();
  assert.equal(routes[0].params.observationId, "first");
  marker(38).props.onTap(); await flush();
  assert.equal(card().props.accessibilityLabel, "둘째 식물 관찰 보기");
  assert.equal(routes.length, 1);
  marker(38).props.onTap();
  assert.equal(card(), null);
  marker(37).props.onTap(); await flush();
  map().props.onTapMap();
  assert.equal(card(), null);
  assert.equal(routes.length, 1);
});

test("지도는 다음 영역의 debounce 중 도착한 이전 응답을 표시하지 않는다", async () => {
  const requests = [];
  const timers = new Map();
  let nextTimer = 0;
  const ui = await component("../src/app/(tabs)/map.tsx", {
    "@mj-studio/react-native-naver-map": { NaverMapView: "NaverMapView", NaverMapMarkerOverlay: "Marker" },
    "@/api/observations": { fetchMapObservations: () => {
      const request = deferred(); requests.push(request); return request.promise;
    } },
  }, {
    setTimeout: (callback) => { timers.set(++nextTimer, callback); return nextTimer; },
    clearTimeout: (id) => timers.delete(id),
  });
  const render = () => ui.render(ui.module.default);
  const map = () => findNode(render(), (node) => node.type === "NaverMapView");
  const runTimer = () => { const [id, callback] = [...timers.entries()][0]; timers.delete(id); callback(); };
  map().props.onCameraIdle({ zoom: 15, region: { latitude: 37, longitude: 127,
    latitudeDelta: 0.1, longitudeDelta: 0.1 } });
  render();
  const cleanup = ui.hooks.effects[1]();
  runTimer();
  assert.equal(requests.length, 1);
  cleanup();
  map().props.onCameraIdle({ zoom: 15, region: { latitude: 38, longitude: 128,
    latitudeDelta: 0.1, longitudeDelta: 0.1 } });
  render();
  ui.hooks.effects[1]();
  requests[0].resolve({ markers: [{ type: "cluster", latitude: 37, longitude: 127, count: 10 }] });
  await flush();
  assert.equal(findNode(render(), (node) => node.type === "Marker"), null);
  runTimer();
  requests[1].resolve({ markers: [{ type: "cluster", latitude: 38, longitude: 128, count: 5 }] });
  await flush();
  assert.equal(findNode(render(), (node) => node.type === "Marker").props.latitude, 38);
});
