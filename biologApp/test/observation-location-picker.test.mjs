import assert from "node:assert/strict";
import test from "node:test";
import { loadTypeScript } from "./helpers/load-typescript.mjs";
import { createHookHarness, deferred, findNode, flush } from "./helpers/render-hooks.mjs";

async function picker({ permission = { granted: true }, position } = {}) {
  const hooks = createHookHarness();
  const alerts = [];
  const saved = [];
  const trackingModes = [];
  let positionCalls = 0;
  const jsx = (type, props) => ({ type, props });
  const module = await loadTypeScript(new URL(
    "../src/features/observation/components/ObservationLocationPickerModal.tsx",
    import.meta.url,
  ), { imports: {
    react: hooks.react,
    "react/jsx-runtime": { jsx, jsxs: jsx },
    "@mj-studio/react-native-naver-map": { NaverMapView: "Map" },
    "expo-location": {
      Accuracy: { Balanced: "Balanced" },
      requestForegroundPermissionsAsync: async () => permission,
      getCurrentPositionAsync: () => {
        positionCalls++;
        return typeof position === "function" ? position()
          : position ?? Promise.resolve({ coords: { latitude: 35.1, longitude: 129.1 } });
      },
    },
    "react-native": {
      StyleSheet: { create: (styles) => styles },
      Modal: "Modal", View: "View", Text: "Text", Pressable: "Pressable",
      ActivityIndicator: "ActivityIndicator", Alert: { alert: (...args) => alerts.push(args) },
    },
    "react-native-safe-area-context": {
      useSafeAreaInsets: () => ({ top: 0, bottom: 0, left: 0, right: 0 }),
    },
  } });
  const render = (visible = true) => hooks.render(() => module.ObservationLocationPickerModal({
    visible, isSaving: false, onCancel() {}, onConfirm: async (location) => saved.push(location),
  }));
  const map = () => findNode(render(), (node) => node.type === "Map");
  const save = () => findNode(render(), (node) => node.type === "Pressable"
    && node.props.children?.props.children === "이 장소로 관찰 저장");
  render();
  map().props.ref.current = { setLocationTrackingMode: (mode) => trackingModes.push(mode) };
  const cleanup = hooks.effects[0]();
  findNode(render(), (node) => node.type === "Modal").props.onShow();
  return { hooks, render, map, save, cleanup, alerts, saved, trackingModes,
    positionCalls: () => positionCalls };
}

test("관찰 위치를 열면 자동으로 현재 위치를 선택하고 네이버 기본 위치 버튼을 사용한다", async () => {
  const ui = await picker();
  await flush();
  assert.equal(ui.positionCalls(), 1);
  assert.equal(ui.map().props.camera.latitude, 35.1);
  assert.equal(ui.map().props.camera.longitude, 129.1);
  assert.equal(ui.map().props.isShowLocationButton, true);
  assert.deepEqual(ui.trackingModes, ["NoFollow"]);
  assert.equal(ui.save().props.disabled, false);
  ui.save().props.onPress();
  assert.equal(ui.saved[0].latitude, 35.1);
  assert.equal(findNode(ui.render(), (node) =>
    node.type === "Text" && node.props.children === "현재 위치로 지도 이동"), null);
});

test("늦은 GPS 결과는 사용자가 지도에서 고른 위치를 덮어쓰지 않는다", async () => {
  const request = deferred();
  const ui = await picker({ position: request.promise });
  await flush();
  ui.map().props.onCameraChanged({ reason: "Gesture" });
  ui.map().props.onCameraIdle({ latitude: 36, longitude: 128 });
  request.resolve({ coords: { latitude: 35.1, longitude: 129.1 } });
  await flush();
  ui.save().props.onPress();
  assert.equal(ui.saved[0].latitude, 36);
  assert.equal(ui.saved[0].longitude, 128);
  assert.equal(ui.map().props.camera.latitude, 37.5665);
});

test("기본 위치 버튼의 추적 이동 후 저장 좌표는 지도 중심으로 갱신된다", async () => {
  const ui = await picker();
  await flush();
  ui.map().props.onCameraChanged({ reason: "Location" });
  ui.map().props.onCameraIdle({ latitude: 35.2, longitude: 129.2 });
  ui.save().props.onPress();
  assert.equal(ui.saved[0].latitude, 35.2);
  assert.equal(ui.saved[0].longitude, 129.2);
});

test("권한 거부와 위치 조회 실패 시 지도를 직접 움직여 저장할 수 있다", async () => {
  for (const options of [
    { permission: { granted: false } },
    { position: () => Promise.reject(new Error("GPS unavailable")) },
  ]) {
    const ui = await picker(options);
    await flush();
    assert.equal(ui.alerts.length, 1);
    assert.doesNotMatch(JSON.stringify(ui.alerts), /GPS unavailable/);
    assert.equal(ui.save().props.disabled, true);
    ui.map().props.onCameraChanged({ reason: "Gesture" });
    ui.map().props.onCameraIdle({ latitude: 36, longitude: 128 });
    assert.equal(ui.save().props.disabled, false);
  }
});

test("닫았다 다시 연 화면에 이전 GPS 결과를 적용하지 않는다", async () => {
  const request = deferred();
  const nextRequest = deferred();
  let calls = 0;
  const ui = await picker({ position: () => (++calls === 1 ? request : nextRequest).promise });
  await flush();
  ui.cleanup();
  ui.render(false);
  ui.render(true);
  ui.hooks.effects[0]();
  findNode(ui.render(), (node) => node.type === "Modal").props.onShow();
  await flush();
  request.resolve({ coords: { latitude: 35.1, longitude: 129.1 } });
  await flush();
  assert.equal(ui.save().props.disabled, true);
  assert.equal(ui.map().props.camera.latitude, 37.5665);
  nextRequest.resolve({ coords: { latitude: 36, longitude: 128 } });
  await flush();
  ui.save().props.onPress();
  assert.equal(ui.saved[0].latitude, 36);
  assert.equal(ui.alerts.length, 0);
});
