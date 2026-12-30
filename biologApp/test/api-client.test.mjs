import assert from "node:assert/strict";
import test from "node:test";
import { loadTypeScript } from "./helpers/load-typescript.mjs";

async function client(fetch, overrides = {}) {
  return loadTypeScript(new URL("../src/api/client.ts", import.meta.url), {
    imports: { "expo/fetch": { fetch } },
    globals: {
      __DEV__: false,
      process: { env: { EXPO_PUBLIC_API_BASE_URL: "https://api.test" } },
      ...overrides,
    },
  });
}

test("기본 HTTP 로깅은 응답을 복제하거나 개인정보 본문을 출력하지 않는다", async () => {
  const logs = [];
  let clones = 0;
  const response = {
    ok: true, status: 200,
    json: async () => ({ email: "test@example.com", latitude: 37 }),
    clone: () => { clones += 1; throw new Error("Unexpected clone"); },
  };
  const { apiRequest } = await client(async () => response, {
    __DEV__: true,
    console: { log: (...args) => logs.push(args) },
  });
  const result = await apiRequest("/api/me");
  assert.equal(result.email, "test@example.com");
  assert.equal(clones, 0);
  assert.doesNotMatch(JSON.stringify(logs), /test@example\.com|latitude/);
});

test("명시적 본문 로깅과 메타데이터는 중첩된 민감정보를 가린다", async () => {
  const logs = [];
  const payload = { nested: [{ recoveryEmail: "test@example.com", latitude: 37,
    password: "fake-password", uploadUrl: "https://test/?signature=fake" }], count: 2 };
  const { apiRequest } = await client(async () => new Response(JSON.stringify(payload), {
    headers: { "content-type": "application/json" },
  }), {
    __DEV__: true,
    console: { log: (...args) => logs.push(args) },
  });
  await apiRequest("/api/test", { logResponseBody: true, metadata: payload });
  await new Promise((resolve) => setImmediate(resolve));
  const serialized = JSON.stringify(logs);
  assert.match(serialized, /REDACTED/);
  assert.doesNotMatch(serialized, /test@example\.com|fake-password|signature=fake/);
});

test("요청 직렬화 실패 시 타이머를 정리하고 네트워크를 호출하지 않는다", async () => {
  let timers = 0;
  let calls = 0;
  const { apiRequest } = await client(async () => { calls += 1; }, {
    setTimeout: () => { timers += 1; return 123; },
    clearTimeout: (id) => { assert.equal(id, 123); timers -= 1; },
  });
  const circular = {};
  circular.self = circular;
  await assert.rejects(apiRequest("/api/test", { json: circular }),
    (error) => error.kind === "configuration");
  assert.equal(timers, 0);
  assert.equal(calls, 0);
});

test("타임아웃과 본문 읽기 타임아웃은 timeout 오류로 분류한다", async () => {
  for (const abortDuringBody of [false, true]) {
    const { apiRequest } = await client(async (_url, { signal }) => {
      const waitForAbort = () => new Promise((_resolve, reject) => {
        signal.addEventListener("abort", () => reject(new Error("Aborted")), { once: true });
      });
      return abortDuringBody
        ? { ok: true, status: 200, json: waitForAbort }
        : waitForAbort();
    });
    await assert.rejects(apiRequest("/api/test", { timeoutMs: 5 }),
      (error) => error.kind === "timeout");
  }
});

test("HTTP 오류, 잘못된 JSON 및 204 응답을 구분한다", async () => {
  const responses = [
    new Response(JSON.stringify({ detail: "거부됨" }), { status: 403 }),
    new Response("invalid json", { status: 200 }),
    new Response(null, { status: 204 }),
  ];
  const { apiRequest } = await client(async () => responses.shift());
  await assert.rejects(apiRequest("/api/test"),
    (error) => error.kind === "http" && error.status === 403 && error.message === "이 작업을 할 수 없어요. 접근 권한을 확인해주세요.");
  await assert.rejects(apiRequest("/api/test"), (error) => error.kind === "invalid-response");
  assert.equal(await apiRequest("/api/test"), undefined);
});

test("인증 실패 요청은 갱신된 토큰으로 한 번만 재시도한다", async () => {
  const tokens = [];
  const module = await client(async (_url, options) => {
    tokens.push(options.headers.get("Authorization"));
    return tokens.length === 1 ? new Response("{}", { status: 401 }) : new Response('{"ok":true}');
  });
  let recoveries = 0;
  module.setAuthenticationRecovery(async (old) => { assert.equal(old, "old"); recoveries++; return "new"; });
  const response = await module.apiRequest("/api/private", { accessToken: "old" });
  assert.equal(response.ok, true);
  assert.deepEqual(tokens, ["Bearer old", "Bearer new"]);
  assert.equal(recoveries, 1);
});

test("재시도도 인증 실패하거나 403이면 추가 갱신하지 않는다", async () => {
  for (const status of [401, 403]) {
    let calls = 0; let recoveries = 0;
    const module = await client(async () => { calls++; return new Response("{}", { status }); });
    module.setAuthenticationRecovery(async () => { recoveries++; return "new"; });
    await assert.rejects(module.apiRequest("/api/private", { accessToken: "old" }), (error) => error.status === status);
    assert.equal(recoveries, status === 401 ? 1 : 0);
    assert.equal(calls, status === 401 ? 2 : 1);
  }
});

test("서버의 기술 설명은 detail, message, title 어느 필드에서도 화면으로 전달하지 않는다", async () => {
  for (const field of ["detail", "message", "title"]) {
    for (const status of [400, 401, 403, 409, 429, 500, 503]) {
      const technical = "InternalException: configuration /internal/path";
      const { apiRequest } = await client(async () => new Response(
        JSON.stringify({ [field]: technical }), { status },
      ));
      await assert.rejects(apiRequest("/api/test"), (error) => {
        assert.equal(error.status, status);
        assert.doesNotMatch(error.message, /InternalException|configuration|internal/);
        assert.match(error.message, /[가-힣]/);
        return true;
      });
    }
  }
});

test("확인된 입력 오류는 유지하고 추가 기술 설명이나 서버 장애 본문은 숨긴다", async () => {
  for (const [status, detail, expected] of [
    [409, "이미 사용 중인 닉네임입니다.", "이미 사용 중인 닉네임입니다."],
    [400, "인증 코드가 올바르지 않습니다.", "인증 코드가 올바르지 않습니다."],
    [429, "오늘 사용할 수 있는 식물 동정 요청을 모두 사용했습니다.", "오늘 사용할 수 있는 식물 이름 찾기 횟수를 모두 사용했어요."],
    [409, "이미 사용 중인 닉네임입니다. InternalException", "정보가 변경되었거나 이미 사용 중이에요. 다시 확인해주세요."],
    [500, "이미 사용 중인 닉네임입니다.", "요청을 처리하지 못했어요. 잠시 후 다시 시도해주세요."],
  ]) {
    const { apiRequest } = await client(async () => new Response(JSON.stringify({ detail }), { status }));
    await assert.rejects(apiRequest("/api/test"), (error) => error.message === expected);
  }
});

test("화면별 오류 안내는 예상하지 못한 오류와 내부 설정 오류를 숨기고 상태별 안내를 유지한다", async () => {
  const { ApiError, getApiErrorMessage } = await client(async () => {});
  const fallback = "프로필을 저장하지 못했어요. 다시 시도해주세요.";
  for (const error of [new Error("Native error"), new ApiError("configuration detail", undefined, "configuration"),
    new ApiError("response detail", 200, "invalid-response")]) {
    assert.equal(getApiErrorMessage(error, fallback), fallback);
  }
  assert.equal(getApiErrorMessage(new ApiError("이미 사용 중인 닉네임입니다.", 409), fallback), "이미 사용 중인 닉네임입니다.");
  assert.equal(getApiErrorMessage(new ApiError("로그인이 필요해요.", 401), fallback, { 401: "다시 로그인해주세요." }), "다시 로그인해주세요.");
});
