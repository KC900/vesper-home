#!/usr/bin/env node
// Regenerates livetv-addon/worker-bundle.js from worker/src/page.js + worker/src/index.js
// so the single-file Cloudflare dashboard paste never drifts from source.
import { readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const dir = dirname(fileURLToPath(import.meta.url));
const page = readFileSync(join(dir, "worker/src/page.js"), "utf8")
  .replace(/^export function configurePage\b/m, "function configurePage");
const index = readFileSync(join(dir, "worker/src/index.js"), "utf8")
  .replace(/^import\s+\{\s*configurePage\s*\}\s+from\s+["']\.\/page\.js["'];?\s*\n/m, "");

const bundle = `${page.trimEnd()}\n\n${index.trimStart()}`;
writeFileSync(join(dir, "worker-bundle.js"), bundle, "utf8");
console.log("Wrote livetv-addon/worker-bundle.js (" + bundle.length + " bytes)");
