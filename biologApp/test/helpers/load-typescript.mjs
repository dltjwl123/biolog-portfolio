import { readFile } from "node:fs/promises";
import vm from "node:vm";
import ts from "typescript";

// Use the installed compiler without changing the app's CommonJS configuration.
export async function loadTypeScript(url, { imports = {}, globals = {} } = {}) {
  const source = await readFile(url, "utf8");
  const { outputText } = ts.transpileModule(source, {
    fileName: url.pathname,
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2022,
      jsx: ts.JsxEmit.ReactJSX,
    },
  });
  const exports = {};
  vm.runInNewContext(outputText, {
    exports,
    require(name) {
      if (!(name in imports)) {
        throw new Error(`Missing test import: ${name}`);
      }
      return imports[name];
    },
    URL, Headers, AbortController, Error, console, setTimeout, clearTimeout,
    ...globals,
  }, { filename: url.pathname });
  return exports;
}
