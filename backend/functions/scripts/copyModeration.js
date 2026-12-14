// Copies the data files the compiled functions read at runtime into lib/ (tsc only emits .ts). Run by `npm run build`.
// - the banned-terms list, the fallback copy (it lives in backend/moderation, outside the functions source dir);
// - the country borders for onFartCreated (src/data, built by scripts/buildCountryBorders.js).
const fs = require("node:fs");
const path = require("node:path");

fs.mkdirSync(path.join(__dirname, "../lib"), { recursive: true });
fs.copyFileSync(
  path.join(__dirname, "../../moderation/banned-terms.json"),
  path.join(__dirname, "../lib/banned-terms.json"),
);

fs.mkdirSync(path.join(__dirname, "../lib/data"), { recursive: true });
fs.copyFileSync(
  path.join(__dirname, "../src/data/country-borders.json"),
  path.join(__dirname, "../lib/data/country-borders.json"),
);
