import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { findBannedTerm, normalizeTerm } from "../src/lib/bannedTerms";
import { flattenBannedTerms, loadBundledBannedTerms } from "../src/lib/bannedTermsList";

/** Shared with the app's Kotlin port (BannedTermParityTest): both sides must agree on every case. */
interface Vectors {
  defaultList: string[];
  cases: { text: string; list?: string[]; expected: string | null }[];
  normalizeTerm: { term: string; expected: string }[];
}
const VECTORS = JSON.parse(
  readFileSync(resolve(__dirname, "../../moderation/banned-terms-vectors.json"), "utf8"),
) as Vectors;

describe("findBannedTerm: shared vectors", () => {
  it.each(VECTORS.cases)("$text", ({ text, list, expected }) => {
    expect(findBannedTerm(text, list ?? VECTORS.defaultList)).toBe(expected);
  });
});

describe("normalizeTerm: shared vectors", () => {
  it.each(VECTORS.normalizeTerm)("$term", ({ term, expected }) => {
    expect(normalizeTerm(term)).toBe(expected);
  });
});

describe("the bundled list (backend/moderation/banned-terms.json)", () => {
  const list = loadBundledBannedTerms();

  it("flattens to unique normalized terms", () => {
    expect(list.version).toBe(1);
    expect(list.terms.length).toBeGreaterThan(150);
    expect(new Set(list.terms).size).toBe(list.terms.length);
    for (const term of list.terms) expect(normalizeTerm(term)).toBe(term);
  });

  it("holds none of the mild profanity of the product voice", () => {
    for (const mild of ["shit", "damn", "crap", "ass", "hell", "piss", "fart", "poop", "butt", "fuck", "bitch", "dick"]) {
      expect(list.terms, mild).not.toContain(mild);
    }
  });

  it("catches its own entries and lets the usual voice through", () => {
    expect(findBannedTerm("go kill yourself", list.terms)).not.toBeNull();
    expect(findBannedTerm("k1ll y0urs3lf", list.terms)).not.toBeNull();
    for (const ok of ["That was a shit fart, damn", "my butt exploded lol", "hell of a crap day", "Scunthorpe assassin class",
      "a bad one, i will remember it", "the therapist said", "kill the lights"]) {
      expect(findBannedTerm(ok, list.terms), ok).toBeNull();
    }
  });

  it("flattenBannedTerms rejects a malformed file", () => {
    expect(() => flattenBannedTerms({ version: 1, slurs: ["a"], sexual: [], threats: "x" })).toThrow();
    expect(() => flattenBannedTerms({ slurs: [], sexual: [], threats: [] })).toThrow();
    expect(flattenBannedTerms({ version: 2, slurs: ["A b"], sexual: ["a  B"], threats: [] }))
      .toEqual({ version: 2, terms: ["a b"] });
  });
});
