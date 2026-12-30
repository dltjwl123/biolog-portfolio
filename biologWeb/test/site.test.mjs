import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { access, readFile } from "node:fs/promises";
import { test } from "node:test";
import vm from "node:vm";

test("지원 이메일은 설정 파일 한 곳에서 유효한 주소로 관리한다", async () => {
  const source = await readFile(new URL("../public/config.js", import.meta.url), "utf8");
  const context = { window: {} };
  vm.runInNewContext(source, context);

  assert.match(
    context.window.BIOLOG_SITE_CONFIG.supportEmail,
    /^[^\s@]+@[^\s@]+\.[^\s@]+$/,
  );
  assert.equal(
    context.window.BIOLOG_SITE_CONFIG.supportEmail,
    "support@example.org",
  );
  assert.equal(
    context.window.BIOLOG_SITE_CONFIG.apiBaseUrl,
    "http://127.0.0.1:8080",
  );
});

test("정적 페이지는 앱의 공식 초록담 심볼 원본을 사용한다", async () => {
  const logo = new URL(
    "../../biologApp/assets/images/brand/chorokdam/01-symbol@2x.png",
    import.meta.url,
  );

  await access(logo);
});

test("정적 사이트 라우터가 안내 페이지와 관리자 화면을 내부 연결한다", async () => {
  const functionCode = await readFile(
    new URL("../routing/handler.js", import.meta.url),
    "utf8",
  );
  const context = vm.createContext({});
  vm.runInContext(functionCode, context);

  const routes = new Map([
    ["/", "/index.html"],
    ["/admin/", "/index.html"],
    ["/admin/users/1", "/index.html"],
    ["/account-deletion", "/index.html"],
    ["/account-deletion/", "/index.html"],
    ["/privacy-policy", "/index.html"],
    ["/privacy-policy/", "/index.html"],
    ["/privacy-policy.html", "/privacy-policy.html"],
    ["/assets/chorokdam-symbol.png", "/assets/chorokdam-symbol.png"],
    ["/unknown/", "/unknown/"],
  ]);
  for (const [uri, expectedUri] of routes) {
    const request = {
      uri,
      method: "GET",
      querystring: { source: { value: "app" } },
      headers: { host: { value: "example.org" } },
    };
    assert.strictEqual(context.handler({ request }), request);
    assert.equal(request.uri, expectedUri);
    assert.equal(request.querystring.source.value, "app");
    assert.equal(request.headers.host.value, "example.org");
  }
});

test("두 DB의 약관 원장 해시는 예시 정책 문서와 일치한다", async () => {
  const html = await readFile(
    new URL("../public/privacy-policy.html", import.meta.url),
    "utf8",
  );
  const policyHash = createHash("sha256").update(html).digest("hex");
  for (const vendor of ["h2", "postgresql"]) {
    const migration = await readFile(
      new URL(
        `../../biologServer/src/main/resources/db/migration/${vendor}/V4__add_legal_terms.sql`,
        import.meta.url,
      ),
      "utf8",
    );
    const seededHashes = [...migration.matchAll(/'[0-9a-f]{64}'/g)].map((match) =>
      match[0].slice(1, -1),
    );
    assert.deepEqual(seededHashes, [policyHash, policyHash]);
  }
});
