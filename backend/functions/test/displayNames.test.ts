import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { findBannedTerm } from "../src/lib/bannedTerms";
import { loadBundledBannedTerms } from "../src/lib/bannedTermsList";
import { ADJECTIVES, NOUNS, generateDisplayName } from "../src/lib/displayNames";

const kotlin = readFileSync(
  resolve(__dirname, "../../../shared/src/commonMain/kotlin/com/ahmetbozkan/fartmap/core/domain/profile/Profile.kt"),
  "utf8",
);

const kotlinList = (name: string): string[] => {
  const block = new RegExp(`val ${name}: List<String> = listOf\\(([\\s\\S]*?)\\)`).exec(kotlin);
  if (!block) throw new Error(`${name} not found in Profile.kt`);
  return [...block[1].matchAll(/"([^"]+)"/g)].map((match) => match[1]);
};

describe("generated display names", () => {
  it("use the same word lists as the app's DisplayNameGenerator", () => {
    expect(ADJECTIVES).toEqual(kotlinList("adjectives"));
    expect(NOUNS).toEqual(kotlinList("nouns"));
  });

  it("always fit the rename rule (3–24 characters, no edge spaces)", () => {
    for (const adjective of ADJECTIVES) {
      for (const noun of NOUNS) {
        const name = `${adjective} ${noun} 99`;
        expect(name.length).toBeLessThanOrEqual(24);
        expect(name).toMatch(/^\S[^\n\r\t]{1,22}\S$/);
      }
    }
  });

  it("never hold a banned term, so a reset can't re-trigger itself", () => {
    const terms = loadBundledBannedTerms().terms;
    for (const adjective of ADJECTIVES) {
      for (const noun of NOUNS) {
        for (let n = 10; n < 100; n++) expect(findBannedTerm(`${adjective} ${noun} ${n}`, terms)).toBeNull();
      }
    }
  });

  it("builds adjective, noun and a 10–99 suffix", () => {
    const picks = [0, 1, 42];
    expect(generateDisplayName(() => picks.shift() ?? 0)).toBe("Sneaky Breeze 42");
  });
});
