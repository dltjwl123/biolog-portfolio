import assert from "node:assert/strict";
import test from "node:test";
import { createHookHarness } from "./helpers/render-hooks.mjs";
import { loadTypeScript } from "./helpers/load-typescript.mjs";

async function countdown() {
  const hooks = createHookHarness();
  const listeners = new Set();
  const timers = new Map();
  let now = 10_000;
  let nextTimer = 0;
  let cleanup;
  const module = await loadTypeScript(
    new URL("../src/features/auth/hooks/useVerificationCountdown.ts", import.meta.url),
    {
      imports: {
        react: hooks.react,
        "react-native": {
          AppState: {
            addEventListener(event, listener) {
              assert.equal(event, "change");
              listeners.add(listener);
              return { remove: () => listeners.delete(listener) };
            },
          },
        },
      },
      globals: {
        Date: { now: () => now },
        setTimeout: (callback) => {
          const id = ++nextTimer;
          timers.set(id, callback);
          return id;
        },
        clearTimeout: (id) => timers.delete(id),
      },
    },
  );
  const value = () => hooks.render(module.useVerificationCountdown);
  return {
    value,
    advance: (milliseconds) => { now += milliseconds; },
    changeState: (state) => { for (const listener of listeners) listener(state); },
    runTimer: () => {
      const [id, callback] = timers.entries().next().value;
      timers.delete(id);
      callback();
    },
    applyEffect: () => {
      cleanup?.();
      value();
      cleanup = hooks.effects[0]();
    },
    unmount: () => cleanup?.(),
    timers,
    listeners,
  };
}

test("이메일 앱에 머문 시간을 반영해 복귀 즉시 남은 시간을 갱신한다", async () => {
  const ui = await countdown();
  ui.value().setRemainingSeconds(180);
  ui.applyEffect();
  ui.changeState("background");
  ui.advance(65_500);
  assert.equal(ui.value().remainingSeconds, 180);
  ui.changeState("active");
  assert.equal(ui.value().remainingSeconds, 115);
  assert.equal(ui.timers.size, 1);
  ui.advance(4_500);
  ui.runTimer();
  assert.equal(ui.value().remainingSeconds, 110);
  ui.unmount();
});

test("백그라운드에서 만료되면 복귀 시 0이 되며 UI 갱신 전에도 만료를 판단한다", async () => {
  const ui = await countdown();
  ui.value().setRemainingSeconds(60);
  ui.applyEffect();
  ui.changeState("background");
  ui.advance(90_000);
  assert.equal(ui.value().getRemainingSeconds(), 0);
  ui.changeState("active");
  assert.equal(ui.value().remainingSeconds, 0);
  assert.equal(ui.timers.size, 0);
  ui.unmount();
  assert.equal(ui.listeners.size, 0);
});

test("재전송은 새 만료 시각을 사용하고 인증 완료·초기화·화면 이탈은 타이머를 정리한다", async () => {
  const ui = await countdown();
  ui.value().setRemainingSeconds(60);
  ui.applyEffect();
  ui.advance(30_000);
  ui.value().setRemainingSeconds(180);
  ui.applyEffect();
  assert.equal(ui.listeners.size, 1);
  assert.equal(ui.timers.size, 1);
  ui.advance(10_000);
  ui.changeState("active");
  assert.equal(ui.value().remainingSeconds, 170);
  ui.value().setRemainingSeconds(0);
  ui.applyEffect();
  assert.equal(ui.value().getRemainingSeconds(), 0);
  assert.equal(ui.value().remainingSeconds, 0);
  assert.equal(ui.listeners.size, 0);
  assert.equal(ui.timers.size, 0);
  ui.value().setRemainingSeconds(60);
  ui.applyEffect();
  ui.unmount();
  assert.equal(ui.listeners.size, 0);
  assert.equal(ui.timers.size, 0);
});

for (const purpose of ["email-signup", "recovery-email"]) {
  test(`${purpose}: 복귀 전 만료된 코드 확인을 막고 만료 안내·재전송·인증 완료를 반영한다`, async () => {
    const hooks = createHookHarness();
    let now = 10_000;
    let onAppStateChange;
    let confirmCalls = 0;
    const countdownModule = await loadTypeScript(
      new URL("../src/features/auth/hooks/useVerificationCountdown.ts", import.meta.url),
      {
        imports: {
          react: hooks.react,
          "react-native": { AppState: {
            addEventListener: (_event, listener) => {
              onAppStateChange = listener;
              return { remove() {} };
            },
          } },
        },
        globals: { Date: { now: () => now }, setTimeout: () => 1, clearTimeout() {} },
      },
    );
    const send = async () => ({ expiresInSeconds: 60 });
    const confirm = async () => { confirmCalls += 1; return { verified: true }; };
    const verificationModule = await loadTypeScript(
      new URL("../src/features/auth/hooks/useEmailVerification.ts", import.meta.url),
      {
        imports: {
          react: hooks.react,
          "@/features/auth/hooks/useVerificationCountdown": countdownModule,
          "@/api/auth": {
            sendEmailVerification: send,
            sendRecoveryEmailVerification: send,
            confirmEmailVerification: confirm,
            confirmRecoveryEmailVerification: confirm,
          },
          "@/api/client": { ApiError: class extends Error {} },
          "@/features/auth/validation": {
            normalizeEmail: (email) => email.trim().toLowerCase(),
            isValidEmail: () => true,
            isValidVerificationCode: (code) => /^\d{6}$/.test(code),
          },
        },
      },
    );
    const value = () => hooks.render(() =>
      verificationModule.useEmailVerification("user@example.com", purpose));
    await value().send();
    value().setCode("123456");
    value();
    const cleanup = hooks.effects[0]();
    now += 90_000;
    await value().confirm();
    assert.equal(confirmCalls, 0);
    onAppStateChange("active");
    assert.equal(value().remainingSeconds, 0);
    assert.match(value().codeError, /만료/);
    await value().send();
    assert.equal(value().remainingSeconds, 60);
    assert.equal(value().codeError, "");
    value().setCode("123456");
    await value().confirm();
    assert.equal(confirmCalls, 1);
    assert.equal(value().verified, true);
    assert.equal(value().remainingSeconds, 0);
    assert.equal(value().codeError, "");
    cleanup();
  });
}
