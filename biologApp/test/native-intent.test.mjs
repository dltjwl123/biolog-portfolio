import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { createRequire } from "node:module";
import test from "node:test";
import { runInNewContext } from "node:vm";

const require = createRequire(import.meta.url);
const ts = require("typescript");
const source = readFileSync(
  new URL("../src/app/+native-intent.ts", import.meta.url),
  "utf8",
);
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS },
});
const exports = {};
runInNewContext(outputText, { exports });
const { redirectSystemPath } = exports;

test("네이버 성공·취소 콜백은 현재 화면을 유지한다", () => {
  for (const initial of [false, true]) {
    for (const path of [
      "demoportfolioauth://thirdPartyLoginResult?result=cancel",
      "demoportfolioauth://thirdPartyLoginResult?result=success",
      "DEMOPORTFOLIOAUTH://thirdPartyLoginResult",
    ]) {
      assert.equal(redirectSystemPath({ path, initial }), null);
    }
  }
});

test("카카오 콜백과 일반 딥링크는 그대로 전달한다", () => {
  for (const path of [
    "biolog://auth/kakao?ticket=test-ticket",
    "biolog://home",
    "/login",
    "demoportfolioauth-other://home",
    "https://example.com/demoportfolioauth",
  ]) {
    assert.equal(redirectSystemPath({ path, initial: false }), path);
  }
});
