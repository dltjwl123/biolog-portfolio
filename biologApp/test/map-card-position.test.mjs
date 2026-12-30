import assert from "node:assert/strict";
import test from "node:test";

import { loadTypeScript } from "./helpers/load-typescript.mjs";
import { createHookHarness, deferred, flush } from "./helpers/render-hooks.mjs";

async function setup() {
  const hooks = createHookHarness();
  const requests = [];
  const mapRef = { current: { coordinateToScreen(selection) {
    const response = deferred();
    requests.push({ selection, response });
    return response.promise;
  } } };
  const { useMapCardPosition } = await loadTypeScript(
    new URL("../src/features/map/hooks/useMapCardPosition.ts", import.meta.url),
    { imports: { react: hooks.react, "react-native": { Animated: { ValueXY: class {
      value = { x: 0, y: 0 };
      setValue({ x, y }) { this.value = { x, y }; }
    } } } } },
  );
  let selection = { observationId: "first", latitude: 37, longitude: 127 };
  const render = () => hooks.render(() => useMapCardPosition(mapRef, selection));
  const select = (value) => { selection = value; render(); return hooks.effects[0](); };
  const cleanup = select(selection);
  return { requests, render, select, cleanup };
}

test("연속 이동 중에도 각 좌표 결과를 반영하고 요청을 직렬화한다", async () => {
  const ui = await setup();
  ui.render().updatePosition();
  ui.render().updatePosition();
  assert.equal(ui.requests.length, 1);
  ui.requests[0].response.resolve({ isValid: true, screenX: 100, screenY: 200 });
  await flush();
  const firstPosition = ui.render().position;
  assert.equal(firstPosition.observationId, "first");
  assert.deepEqual(ui.render().translation.value, { x: 100, y: 200 });
  assert.equal(ui.requests.length, 2);
  ui.render().updatePosition();
  ui.requests[1].response.resolve({ isValid: true, screenX: 150, screenY: 250 });
  await flush();
  assert.deepEqual(ui.render().translation.value, { x: 150, y: 250 });
  assert.equal(ui.render().position, firstPosition);
  assert.equal(ui.requests.length, 3);
  ui.requests[2].response.resolve({ isValid: true, screenX: 180, screenY: 280 });
  await flush();
  assert.deepEqual(ui.render().translation.value, { x: 180, y: 280 });
  assert.equal(ui.render().position, firstPosition);
});

test("다른 마커를 선택하면 늦게 도착한 이전 카드 위치를 버린다", async () => {
  const ui = await setup();
  ui.cleanup();
  ui.select({ observationId: "second", latitude: 38, longitude: 128 });
  assert.equal(ui.requests.length, 1);
  ui.requests[0].response.resolve({ isValid: true, screenX: 100, screenY: 200 });
  await flush();
  assert.equal(ui.render().position, null);
  assert.equal(ui.requests[1].selection.observationId, "second");
  ui.requests[1].response.resolve({ isValid: true, screenX: 300, screenY: 400 });
  await flush();
  assert.equal(ui.render().position.observationId, "second");
  assert.deepEqual(ui.render().translation.value, { x: 300, y: 400 });
});

test("카드를 닫은 뒤 좌표 응답이 도착해도 카드가 다시 나타나지 않는다", async () => {
  const ui = await setup();
  ui.cleanup();
  ui.select(null);
  ui.requests[0].response.resolve({ isValid: true, screenX: 100, screenY: 200 });
  await flush();
  assert.equal(ui.render().position, null);
  assert.equal(ui.requests.length, 1);
});

test("좌표가 유효하지 않거나 변환이 실패하면 잘못된 위치에 카드를 표시하지 않는다", async () => {
  const ui = await setup();
  ui.requests[0].response.resolve({ isValid: true, screenX: 100, screenY: 200 });
  await flush();
  assert.equal(ui.render().translation.value.x, 100);
  ui.render().updatePosition();
  ui.requests[1].response.resolve({ isValid: false, screenX: 0, screenY: 0 });
  await flush();
  assert.equal(ui.render().position, null);
  ui.render().updatePosition();
  ui.requests[2].response.reject(new Error("좌표 변환 실패"));
  await flush();
  assert.equal(ui.render().position, null);
});
