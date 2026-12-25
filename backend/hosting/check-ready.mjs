// Stops a hosting deploy while a public page still has a [[PLACEHOLDER]] (backend/firebase.json `predeploy`).
// Usage: node hosting/check-ready.mjs   Exits 1 and lists what is missing.
import { readdirSync, readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const dir = fileURLToPath(new URL("./public/", import.meta.url));
const missing = new Map();
for (const file of readdirSync(dir).filter((name) => name.endsWith(".html"))) {
  for (const [, name] of readFileSync(dir + file, "utf8").matchAll(/\[\[([A-Z_]+)\]\]/g)) {
    missing.set(name, (missing.get(name) ?? new Set()).add(file));
  }
}
if (missing.size > 0) {
  console.error("Not ready to publish. Fill these in first (backend/hosting/README.md):");
  for (const [name, files] of missing) console.error(`  ${name}: ${[...files].join(", ")}`);
  process.exit(1);
}
console.log("Public pages: no placeholders left.");
