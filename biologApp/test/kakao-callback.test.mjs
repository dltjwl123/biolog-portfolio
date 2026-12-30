import assert from "node:assert/strict";
import test from "node:test";

import { loadTypeScript } from "./helpers/load-typescript.mjs";

const { KakaoCallbackError, parseKakaoCallback } = await loadTypeScript(
  new URL("../src/features/auth/services/kakaoCallback.ts", import.meta.url),
);

test("카카오 콜백에서 일회용 티켓을 추출한다", () => {
  assert.equal(
    parseKakaoCallback("biologdemo://auth/kakao?ticket=one-time-ticket"),
    "one-time-ticket",
  );
});

test("카카오 인증 취소 응답은 조용히 종료한다", () => {
  assert.equal(
    parseKakaoCallback(
      "biologdemo://auth/kakao?error=authorization_failed",
    ),
    null,
  );
});

test("다른 콜백 주소와 중복 티켓을 거부한다", () => {
  assert.throws(
    () => parseKakaoCallback("biologdemo://attacker/kakao?ticket=value"),
    KakaoCallbackError,
  );
  assert.throws(
    () =>
      parseKakaoCallback(
        "biologdemo://auth/kakao?ticket=first&ticket=second",
      ),
    KakaoCallbackError,
  );
});
