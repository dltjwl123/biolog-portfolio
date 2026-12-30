import assert from "node:assert/strict";
import test from "node:test";
import { readFile } from "node:fs/promises";
import vm from "node:vm";
import ts from "typescript";
import React from "react";
import { createHookHarness, deferred, flush } from "../../biologApp/test/helpers/render-hooks.mjs";

async function module(name, imports, globals = {}) {
  const source = await readFile(new URL(`../src/${name}`, import.meta.url), "utf8");
  const compiled = ts.transpileModule(source, { compilerOptions: {
    module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, jsx: ts.JsxEmit.React,
    esModuleInterop: true,
  } }).outputText;
  const exports = {};
  vm.runInNewContext(compiled, { exports, require: (name) => {
    if (!(name in imports)) throw new Error(`Missing import ${name}`);
    return imports[name];
  }, AbortController, setTimeout, clearTimeout, navigator: {}, ...globals });
  return exports;
}

function elements(tree) {
  if (!React.isValidElement(tree)) return [];
  return [tree, ...React.Children.toArray(tree.props.children).flatMap(elements)];
}
async function publicPage(post) {
  const hooks = createHookHarness();
  const imports = { react: { ...React, ...hooks.react }, "./api": { publicPost: post } };
  for (const name of ["privacy-policy", "deletion-introduction", "deletion-scope"]) {
    imports[`./${name}.html?raw`] = await readFile(new URL(`../src/${name}.html`, import.meta.url), "utf8");
  }
  const loaded = await module("PublicPage.tsx", imports, { location: { pathname: "/account-deletion/" } });
  const find = (predicate) => elements(hooks.render(() => loaded.PublicPage())).find(predicate);
  return {
    input: (id, value) => find((node) => node.props.id === id).props.onChange({ target: { value, checked: value } }),
    send: () => find((node) => node.type === "button" && node.props.type === "button").props.onClick(),
    submit: () => find((node) => node.type === "form").props.onSubmit({ preventDefault() {} }),
    find,
  };
}

test("React 탈퇴 폼은 중복 인증 요청을 막고 기존 API로 인증·삭제를 전송한다", async () => {
  const sent = deferred();
  const requests = [];
  const page = await publicPage(async (path, body) => { requests.push({ path, body }); if (requests.length === 1) await sent.promise; });
  page.input("nickname", "초록담사용자"); page.input("recoveryEmail", "test@example.com");
  page.send(); page.send();
  assert.equal(requests.length, 1);
  assert.equal(page.find((node) => node.type === "fieldset").props.disabled, true);
  sent.resolve(); await flush();
  page.input("verificationCode", "123456");
  page.find((node) => node.type === "input" && node.props.type === "checkbox").props.onChange({ target: { checked: true } });
  page.submit(); await flush();
  assert.equal(requests[1].path, "/api/account-deletion/requests");
  assert.equal(requests[1].body.verificationCode, "123456");
  assert.equal(requests[1].body.agreedToDeletion, true);
  assert.match(page.find((node) => node.props.role === "status").props.children, /계정 접근이 즉시 차단/);
});

test("React 탈퇴 폼은 계정 정보 변경 후 재인증을 요구한다", async () => {
  const requests = [];
  const page = await publicPage(async (path) => { requests.push(path); });
  page.input("nickname", "초록담사용자"); page.input("recoveryEmail", "test@example.com");
  page.send(); await flush();
  page.input("nickname", "다른사용자"); page.submit(); await flush();
  assert.equal(requests.length, 1);
  assert.match(page.find((node) => node.props.role === "status").props.children, /인증번호와 삭제 동의/);
});

test("관리자 요청은 쿠키와 CSRF 헤더를 사용하고 동시에 만료돼도 갱신은 한 번 수행한다", async () => {
  let rotations = 0;
  let active = false;
  const calls = [];
  const loaded = await module("api.ts", {}, {
    window: { BIOLOG_SITE_CONFIG: { apiBaseUrl: "https://api.test" } },
    fetch: async (url, options) => {
      calls.push(options);
      if (url.endsWith("/refresh")) { rotations++; active = true; return new Response("{}", { status: 200 }); }
      return active ? new Response('{"ok":true}', { status: 200 }) : new Response("{}", { status: 401 });
    },
  });
  await Promise.all([loaded.adminApi("/api/admin/users"), loaded.adminApi("/api/admin/users")]);
  assert.equal(rotations, 1);
  assert.ok(calls.every((options) => options.credentials === "include" && options.headers["X-Admin-Request"] === "true"));
});

test("관리자 권한 부족은 토큰 갱신을 시도하지 않는다", async () => {
  let calls = 0;
  const loaded = await module("api.ts", {}, {
    window: { BIOLOG_SITE_CONFIG: { apiBaseUrl: "https://api.test" } },
    fetch: async () => { calls++; return new Response("{}", { status: 403 }); },
  });
  await assert.rejects(loaded.adminApi("/api/admin/users"), (error) => error.status === 403);
  assert.equal(calls, 1);
});

test("관리자 화면은 기존 신고 조치와 사용자 차단·탈퇴를 연결하며 사유·닉네임 확인을 요구한다", async () => {
  const hooks = createHookHarness();
  const calls = [];
  let detail = { caseId: "case-test", targetType: "OBSERVATION", status: "OPEN", reportCount: 1,
    lastReportedAt: "2026-10-01T00:00:00Z", snapshot: { observerNickname: "대상사용자", speciesName: "소나무" },
    ownerUserId: 7, imageUrls: [], targetAvailable: true, targetChanged: false, reports: [], actions: [] };
  let user = { id: 7, nickname: "대상사용자", blocked: false, deleted: false, deletionStatus: null };
  const loaded = await module("AdminPage.tsx", {
    react: { ...React, ...hooks.react },
    "./api": { ApiError: class ApiError extends Error {}, adminApi: async (path, body) => {
      calls.push({ path, body });
      if (path === "/api/admin/auth/me") return { id: "admin-test", email: "operator@example.com" };
      if (path.includes("?status=")) return [detail];
      if (path.endsWith("/case-test/hide")) { detail = { ...detail, status: "HIDDEN" }; return detail; }
      if (path.endsWith("/case-test")) return detail;
      if (path.endsWith("/sanctions")) return [];
      if (path.endsWith("/block")) { user = { ...user, blocked: true }; return user; }
      if (path.endsWith("/deletion-requests")) { user = { ...user, deleted: true, nickname: null, deletionStatus: "COMPLETED" }; return { status: "COMPLETED" }; }
      if (path === "/api/admin/users/7") return user;
      if (path.startsWith("/api/admin/users?")) return { items: [user], hasNext: false };
      throw new Error(`Unexpected API ${path}`);
    } },
  }, { document: { title: "" }, window: { confirm: () => true } });
  const render = () => elements(hooks.render(() => loaded.AdminPage()));
  const button = (name) => render().find((node) => node.type === "button" && node.props.children === name);
  const input = (id, value) => render().find((node) => node.props.id === id).props.onChange({ target: { value } });
  render(); hooks.effects[0](); await flush(); render(); hooks.effects[1](); await flush();
  button("상세").props.onClick(); await flush();
  assert.equal(button("콘텐츠 삭제"), undefined);
  button("비공개 처리").props.onClick(); await flush();
  assert.equal(calls.filter((call) => call.path.endsWith("/hide")).length, 0);
  input("case-reason", "신고 검토 후 비공개"); button("비공개 처리").props.onClick(); await flush();
  assert.equal(calls.find((call) => call.path.endsWith("/hide")).body.note, "신고 검토 후 비공개");
  assert.ok(button("콘텐츠 삭제"));
  button("작성자 관리").props.onClick(); await flush();
  input("user-reason", "반복 위반"); button("로그인 차단").props.onClick(); await flush();
  assert.ok(button("차단 해제"));
  input("user-reason", "강제 탈퇴"); input("delete-nickname", "다른 사용자"); button("강제 탈퇴 처리").props.onClick(); await flush();
  assert.equal(calls.filter((call) => call.path.endsWith("/deletion-requests")).length, 0);
  input("delete-nickname", "대상사용자"); button("강제 탈퇴 처리").props.onClick(); await flush();
  assert.equal(calls.find((call) => call.path.endsWith("/deletion-requests")).body.nickname, "대상사용자");
  assert.equal(calls.find((call) => call.path.endsWith("/deletion-requests")).body.reason, "강제 탈퇴");
  assert.equal(button("강제 탈퇴 처리"), undefined);
});


test("관리자 로그인은 이메일 인증번호를 요청하고 비밀번호 없이 로그인한다", async () => {
  const hooks = createHookHarness();
  const calls = [];
  class ApiError extends Error { constructor(status) { super("인증 실패"); this.status = status; } }
  const loaded = await module("AdminPage.tsx", {
    react: { ...React, ...hooks.react },
    "./api": { ApiError, adminApi: async (path, body) => {
      if (path === "/api/admin/auth/me") throw new ApiError(401);
      calls.push({ path, body });
      if (path === "/api/admin/auth/code") return;
      if (path === "/api/admin/auth/login") return { admin: { id: "test-admin", email: body.email } };
      throw new Error(`Unexpected API ${path}`);
    } },
  }, { document: { title: "" } });
  const render = () => elements(hooks.render(() => loaded.AdminPage()));
  render(); hooks.effects[0](); await flush();
  const input = (id, value) => render().find((node) => node.props.id === id).props.onChange({ target: { value } });
  input("admin-email", "admin@example.com");
  render().find((node) => node.type === "button" && node.props.type === "button").props.onClick();
  await flush();
  assert.equal(calls[0].path, "/api/admin/auth/code");
  assert.equal(calls[0].body.email, "admin@example.com");
  assert.equal(render().some((node) => node.props.type === "password"), false);
  input("admin-code", "123456");
  render().find((node) => node.type === "form").props.onSubmit({ preventDefault() {} });
  await flush();
  assert.equal(calls[1].path, "/api/admin/auth/login");
  assert.deepEqual(Object.keys(calls[1].body).sort(), ["code", "email"]);
  assert.equal(calls[1].body.code, "123456");
  assert.ok(render().find((node) => node.type === "button" && node.props.children === "로그아웃"));
});

test("관리자 인증번호 요청·로그인 실패에는 세션 갱신을 시도하지 않는다", async () => {
  const calls = [];
  const loaded = await module("api.ts", {}, {
    window: { BIOLOG_SITE_CONFIG: { apiBaseUrl: "https://api.test" } },
    fetch: async (url) => { calls.push(url); return new Response("{}", { status: 401 }); }, Response,
  });
  for (const path of ["/api/admin/auth/code", "/api/admin/auth/login"])
    await assert.rejects(loaded.adminApi(path, { email: "admin@example.com", code: "123456" }), (error) => error.status === 401);
  assert.equal(calls.length, 2);
});

class AdminTestError extends Error {
  constructor(message, status) { super(message); this.status = status; }
}

async function adminPage(api, globals = {}) {
  const hooks = createHookHarness();
  const loaded = await module("AdminPage.tsx", {
    react: { ...React, ...hooks.react }, "./api": { adminApi: api, ApiError: AdminTestError },
  }, { Error, document: { title: "" }, window: { confirm: () => true, matchMedia: () => ({ matches: false }) }, ...globals });
  const render = () => elements(hooks.render(() => loaded.AdminPage()));
  const find = (predicate) => render().find(predicate);
  const button = (name) => find((node) => node.type === "button" && node.props.children === name);
  const input = (id, value) => find((node) => node.props.id === id).props.onChange({ target: { value } });
  const hasText = (value) => render().some((node) => typeof node.props.children === "string" && node.props.children.includes(value));
  render(); hooks.effects[0](); await flush();
  return { hooks, render, find, button, input, hasText };
}

test("회원 상세는 로딩·빈 이력·실패를 구분하고 선택할 때만 스크롤한다", async () => {
  const history = deferred();
  let historyResult = () => history.promise;
  let reducedMotion = false;
  const scrolls = [];
  const users = [7, 8].map((id) => ({ id, nickname: `사용자${id}`, blocked: false, deleted: false, deletionStatus: null }));
  const page = await adminPage(async (path) => {
    if (path === "/api/admin/auth/me") return { id: "admin", email: "operator@example.com" };
    if (path.startsWith("/api/admin/users?")) return { items: users, hasNext: false };
    if (path.endsWith("/sanctions")) return historyResult();
    return users.find((user) => path === `/api/admin/users/${user.id}`);
  }, { window: { matchMedia: () => ({ matches: reducedMotion }) } });
  page.button("사용자 관리").props.onClick(); page.render(); page.hooks.effects[1](); await flush();
  const details = () => page.render().filter((node) => node.type === "button" && node.props.children === "상세");
  details()[0].props.onClick(); await flush();
  assert.equal(page.hasText("제재 이력을 조회 중"), true);
  assert.equal(page.hasText("제재 이력이 없습니다"), false);
  const scroll = () => {
    page.find((node) => node.props.className === "card admin-user-detail").props.ref.current = { scrollIntoView: (options) => scrolls.push(options) };
    page.hooks.effects[3]();
  };
  scroll(); assert.equal(scrolls[0].behavior, "smooth");
  history.resolve([]); await flush();
  assert.equal(page.hasText("제재 이력이 없습니다"), true);
  page.button("새로고침").props.onClick(); await flush(); scroll();
  assert.equal(scrolls.length, 1);
  historyResult = async () => [{ id: "sanction", action: "BLOCK", actor: "admin", reason: "위반", createdAt: "2026-10-13T00:00:00Z" }];
  reducedMotion = true; details()[0].props.onClick(); await flush(); scroll();
  assert.equal(scrolls[1].behavior, "instant");
  assert.equal(page.hasText("위반"), true);
  historyResult = async () => { throw new AdminTestError("이력 조회 권한이 없습니다.", 403); };
  details()[1].props.onClick(); await flush();
  assert.equal(page.hasText("위반"), false);
  assert.equal(page.hasText("제재 이력이 없습니다"), false);
  assert.equal(page.hasText("이력 조회 권한이 없습니다"), true);
  const toolbar = page.find((node) => node.props.className === "admin-list-toolbar");
  assert.equal(elements(toolbar).some((node) => node.props.children === "새로고침"), true);
  assert.equal(elements(page.find((node) => node.type === "form")).some((node) => node.props.children === "새로고침"), false);
});

test("제재 피드백은 입력·서버·통신 실패와 성공 후 조회 실패를 구분한다", async () => {
  let user = { id: 7, nickname: "대상사용자", blocked: false, deleted: false, deletionStatus: null };
  let actionError = new AdminTestError("사용자를 찾을 수 없습니다.", 404);
  let failHistory = false;
  let pending = null;
  let posts = 0;
  const page = await adminPage(async (path, body) => {
    if (path === "/api/admin/auth/me") return { id: "admin", email: "operator@example.com" };
    if (path.startsWith("/api/admin/users?")) return { items: [user], hasNext: false };
    if (path.endsWith("/sanctions")) { if (failHistory) throw new Error("조회 연결 실패"); return []; }
    if (!body) return user;
    posts++; if (pending) await pending.promise;
    if (actionError) throw actionError;
    user = { ...user, blocked: path.endsWith("/block"), deleted: path.endsWith("/deletion-requests") };
    return user.deleted ? { status: "PENDING" } : user;
  });
  page.button("사용자 관리").props.onClick(); page.render(); page.hooks.effects[1](); await flush();
  page.button("상세").props.onClick(); await flush();
  page.button("로그인 차단").props.onClick(); assert.equal(page.hasText("제재 사유를 입력"), true); assert.equal(posts, 0);
  page.input("user-reason", "반복 위반"); page.button("로그인 차단").props.onClick(); await flush();
  assert.equal(page.hasText("사용자를 찾을 수 없습니다"), true);
  actionError = new Error("요청 시간이 초과되었습니다.");
  page.button("로그인 차단").props.onClick(); await flush();
  assert.equal(page.hasText("처리 결과를 확인할 수 없습니다"), true);
  actionError = null; pending = deferred();
  const block = page.button("로그인 차단"); block.props.onClick(); block.props.onClick();
  assert.equal(page.hasText("제재 요청을 처리 중"), true); assert.equal(posts, 3);
  pending.resolve(); await flush(); pending = null;
  assert.equal(page.hasText("로그인 차단했습니다"), true);
  failHistory = true;
  assert.equal(page.find((node) => node.props.id === "user-reason").props.value, "");
  page.button("차단 해제").props.onClick(); await flush();
  assert.equal(page.hasText("로그인 차단을 해제했습니다"), true);
  assert.equal(page.hasText("제재는 처리되었으나 최신 정보 조회에 실패"), true);
  assert.ok(page.button("로그인 차단"));
  failHistory = false;
  page.input("user-reason", "탈퇴 사유"); page.input("delete-nickname", "다른 사용자"); page.button("강제 탈퇴 처리").props.onClick();
  assert.equal(page.hasText("대상 닉네임을 정확히"), true);
  page.input("delete-nickname", "대상사용자"); page.button("강제 탈퇴 처리").props.onClick(); await flush();
  assert.equal(page.hasText("강제 탈퇴 요청이 접수되었습니다"), true);
  assert.equal(page.hasText("제재는 처리되었으나"), false);
  assert.equal(page.button("강제 탈퇴 처리"), undefined);
});

test("로그인 타이머는 절대시각·재전송·이메일별 대기·만료·정리를 처리한다", async () => {
  let time = 1000000;
  let tick;
  const listeners = new Map();
  let cleared = 0;
  let failed = false;
  const calls = [];
  class ClockDate extends Date { static now() { return time; } }
  const eventTarget = (name) => ({
    addEventListener: (type, callback) => listeners.set(`${name}:${type}`, callback),
    removeEventListener: (type) => listeners.delete(`${name}:${type}`),
  });
  const page = await adminPage(async (path) => {
    if (path === "/api/admin/auth/me") throw new AdminTestError("인증 필요", 401);
    calls.push(path);
    if (path.endsWith("/code")) { if (failed) throw new Error("발송 실패"); time += 2000; return; }
    return { admin: { id: "admin", email: "operator@example.com" } };
  }, { Date: ClockDate, setInterval: (callback) => { tick = callback; return 1; }, clearInterval: () => { cleared++; },
    window: eventTarget("window"), document: { title: "", ...eventTarget("document") } });
  const send = () => page.find((node) => node.type === "button" && node.props.type === "button");
  const timerText = () => React.Children.toArray(page.find((node) => node.props.role === "timer").props.children).join("");
  const submit = () => page.find((node) => node.type === "form").props.onSubmit({ preventDefault() {} });
  page.input("admin-email", "Operator@example.com"); send().props.onClick(); await flush();
  assert.equal(timerText(), "남은 시간 02:58"); assert.equal(send().props.disabled, true);
  send().props.onClick(); assert.equal(calls.length, 1);
  page.render(); let cleanup = page.hooks.effects[2]();
  time += 59000; tick(); assert.equal(send().props.disabled, false);
  const beforeFailure = timerText();
  failed = true; send().props.onClick(); await flush();
  assert.equal(timerText(), beforeFailure); assert.equal(send().props.disabled, false);
  failed = false;
  page.input("admin-code", "123456"); send().props.onClick(); await flush();
  assert.equal(page.find((node) => node.props.id === "admin-code").props.value, "");
  assert.equal(timerText(), "남은 시간 02:58");
  cleanup(); page.render(); cleanup = page.hooks.effects[2]();
  page.input("admin-email", "another@example.com"); assert.equal(send().props.disabled, false);
  assert.equal(page.find((node) => node.props.role === "timer"), undefined);
  page.input("admin-email", "operator@example.com"); assert.equal(send().props.disabled, true);
  time += 60000; listeners.get("window:focus")();
  assert.equal(send().props.disabled, false);
  failed = true; send().props.onClick(); await flush();
  assert.equal(page.find((node) => node.props.role === "timer"), undefined);
  assert.equal(page.hasText("발송 실패"), true);
  failed = false; send().props.onClick(); await flush();
  cleanup(); page.render(); cleanup = page.hooks.effects[2]();
  time += 180000; listeners.get("document:visibilitychange")();
  assert.equal(page.hasText("인증번호가 만료"), true);
  assert.equal(page.find((node) => node.type === "button" && node.props.type === "submit").props.disabled, true);
  submit(); await flush(); assert.equal(calls.some((path) => path.endsWith("/login")), false);
  send().props.onClick(); await flush();
  cleanup(); page.render(); cleanup = page.hooks.effects[2]();
  page.input("admin-code", "123456"); submit(); await flush();
  cleanup(); page.render(); assert.equal(page.hooks.effects[2](), undefined);
  assert.equal(listeners.size, 0); assert.equal(cleared, 4);
  assert.ok(page.button("로그아웃"));
});

test("차단 기간을 선택하고 직접입력은 양의 정수만 전송하며 해제는 사유 없이 전송한다", async () => {
  let user = { id: 7, nickname: "사용자", blocked: false, deleted: false, deletionStatus: null, blockedUntil: null };
  const posts = [];
  const page = await adminPage(async (path, body) => {
    if (path === "/api/admin/auth/me") return { id: "admin", email: "operator@example.com" };
    if (path.startsWith("/api/admin/users?")) return { items: [user], hasNext: false };
    if (path.endsWith("/sanctions")) return [];
    if (body) {
      posts.push({ path, body });
      user = { ...user, blocked: path.endsWith("/block"), blockedUntil: path.endsWith("/block") ? "2026-11-01T00:00:00Z" : null };
    }
    return user;
  });
  page.button("사용자 관리").props.onClick(); page.render(); page.hooks.effects[1](); await flush();
  page.button("상세").props.onClick(); await flush();
  assert.equal(page.button("차단 해제").props.disabled, true);
  for (const days of [1, 7, 30, 12]) {
    page.input("user-reason", "반복 위반");
    page.input("block-period", days === 12 ? "custom" : String(days));
    if (days === 12) {
      for (const invalid of ["", "0", "-1", "1.5", "36501"]) {
        page.input("custom-block-days", invalid);
        const before = posts.length;
        page.button("로그인 차단").props.onClick(); await flush();
        assert.equal(posts.length, before);
      }
      page.input("custom-block-days", "12");
    }
    page.button("로그인 차단").props.onClick(); await flush();
    assert.equal(posts.at(-1).body.days, days);
    assert.equal(posts.at(-1).body.reason, "반복 위반");
    assert.equal(page.button("로그인 차단").props.disabled, true);
    assert.equal(page.button("차단 해제").props.disabled, false);
    assert.equal(page.find((node) => node.props.id === "user-reason").props.value, "");
    page.button("차단 해제").props.onClick(); await flush();
    assert.equal(posts.at(-1).path, "/api/admin/users/7/unblock");
    assert.equal(JSON.stringify(posts.at(-1).body), "{}");
  }
});
