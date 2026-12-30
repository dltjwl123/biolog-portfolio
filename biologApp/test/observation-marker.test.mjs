import assert from "node:assert/strict";
import test from "node:test";

import { loadTypeScript } from "./helpers/load-typescript.mjs";

const jsx = (type, props) => ({ type, props });
const { ObservationMarker } = await loadTypeScript(
  new URL("../src/features/map/components/ObservationMarker.tsx", import.meta.url),
  { imports: {
    "react/jsx-runtime": { jsx, jsxs: jsx },
    "react-native": { View: "View", Text: "Text", StyleSheet: { create: (value) => value } },
    "@mj-studio/react-native-naver-map": { NaverMapMarkerOverlay: "Marker" },
  } },
);
const onTap = () => {};
const observation = { latitude: 37, longitude: 127, isMine: false, isObscured: false };

test("촬영·앨범 관찰은 일반·선택 상태에서 동일한 마커를 사용한다", () => {
  for (const flags of [
    { isMine: false, isObscured: false },
    { isMine: true, isObscured: false },
    { isMine: false, isObscured: true },
  ]) {
    for (const selected of [false, true]) {
      const camera = ObservationMarker({ observation: {
        ...observation, ...flags, isUserSelectedLocation: false,
      }, selected, onTap });
      const album = ObservationMarker({ observation: {
        ...observation, ...flags, isUserSelectedLocation: true,
      }, selected, onTap });
      assert.deepEqual(camera, album);
    }
  }
});

test("내 관찰·위치 흐림·선택 상태는 계속 시각적으로 구분하고 마커 터치를 전달한다", () => {
  const normal = ObservationMarker({ observation, onTap });
  const mine = ObservationMarker({ observation: { ...observation, isMine: true }, onTap });
  const obscured = ObservationMarker({ observation: { ...observation, isObscured: true }, onTap });
  const selected = ObservationMarker({ observation, selected: true, onTap });
  assert.notDeepEqual(normal.props.children, mine.props.children);
  assert.notDeepEqual(normal.props.children, obscured.props.children);
  assert.notDeepEqual(normal.props.children, selected.props.children);
  assert.equal(normal.props.onTap, onTap);
  assert.equal(selected.props.onTap, onTap);
});
