import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

/** Exported functions that must not reach prod. Add a name only with a comment that gives the reason. */
const DEV_ONLY_FUNCTIONS: string[] = [
  // monetization-plumbing chunk 2: needs the REVENUECAT_* secrets in prod's Secret Manager and a passed sandbox test
  // (chunk 7) first; it reaches prod with the store launch.
  "revenueCatWebhook",
  // monetization-plumbing chunk 3: needs the owner's AdMob ad unit and a passed test ad (chunk 7) first.
  "admobRewardCallback",
  // monetization-plumbing chunk 4: needs REVENUECAT_API_KEY in prod; goes to prod together with revenueCatWebhook.
  "onAccountDeletionRevenueCat",
];

const HOW_TO_FIX = "add it to PROD_FUNCTIONS on purpose, or to DEV_ONLY_FUNCTIONS in this test with a reason";
const PREFIX = "functions:";

const read = (path: string): string => readFileSync(resolve(__dirname, path), "utf8");

const exported = [...read("../src/index.ts").matchAll(/^export const (\w+)\s*=/gm)].map((match) => match[1]);
const prodLine = /^\s*PROD_FUNCTIONS:\s*(\S+)\s*$/m.exec(read("../../../.github/workflows/deploy-backend.yml"));
const prodEntries = prodLine ? prodLine[1].split(",") : [];
const prod = prodEntries.map((entry) => entry.replace(PREFIX, ""));

describe("prod deploy list (.github/workflows/deploy-backend.yml)", () => {
  it("finds the exports and the PROD_FUNCTIONS line", () => {
    expect(exported, "no `export const` found in src/index.ts").not.toHaveLength(0);
    expect(prodLine, "PROD_FUNCTIONS line not found in deploy-backend.yml").not.toBeNull();
  });

  it("has no export form the guard can't read", () => {
    const unread = read("../src/index.ts")
      .split(/\r?\n/)
      .filter((line) => line.startsWith("export") && !/^export const \w+\s*=/.test(line));
    expect(unread, "use `export const <name> =` in src/index.ts, or teach this test the new form").toEqual([]);
  });

  it("prefixes every PROD_FUNCTIONS entry with functions:", () => {
    const unprefixed = prodEntries.filter((entry) => !entry.startsWith(PREFIX));
    expect(unprefixed, `PROD_FUNCTIONS entries without "${PREFIX}"`).toEqual([]);
  });

  it("lists no function twice", () => {
    const duplicates = prod.filter((name, index) => prod.indexOf(name) !== index);
    expect(duplicates, "duplicate PROD_FUNCTIONS entries").toEqual([]);
  });

  it("puts every exported function in the prod or the dev-only list", () => {
    const unlisted = exported.filter((name) => !prod.includes(name) && !DEV_ONLY_FUNCTIONS.includes(name));
    expect(unlisted, `unlisted: ${unlisted.join(", ")}; ${HOW_TO_FIX}`).toEqual([]);
  });

  it("lists only exported functions in PROD_FUNCTIONS", () => {
    const unknown = prod.filter((name) => !exported.includes(name));
    expect(unknown, `in PROD_FUNCTIONS but not exported: ${unknown.join(", ")}; ${HOW_TO_FIX}`).toEqual([]);
  });

  it("keeps the prod and dev-only lists apart", () => {
    const both = DEV_ONLY_FUNCTIONS.filter((name) => prod.includes(name));
    expect(both, `in both lists: ${both.join(", ")}; ${HOW_TO_FIX}`).toEqual([]);
  });
});
