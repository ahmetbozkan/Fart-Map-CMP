// Copies the banned-terms list next to the compiled functions so the deployed bundle has the fallback copy
// (the list lives in backend/moderation, outside the functions source dir). Run by `npm run build`.
const fs = require("node:fs");
const path = require("node:path");

fs.mkdirSync(path.join(__dirname, "../lib"), { recursive: true });
fs.copyFileSync(
  path.join(__dirname, "../../moderation/banned-terms.json"),
  path.join(__dirname, "../lib/banned-terms.json"),
);
