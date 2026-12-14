import { describe, expect, it } from "vitest";
import { findBannedTerm, normalizeTerm } from "../src/lib/bannedTerms";
import { flattenBannedTerms, loadBundledBannedTerms } from "../src/lib/bannedTermsList";

const LIST = ["nigger", "faggot", "cunt", "rape", "kill yourself", "kys", "ill kill you", "porn", "blow job", "xxx", "fag"];
const hit = (text: string) => findBannedTerm(text, LIST);

describe("findBannedTerm: matches", () => {
  it("finds a word and a phrase, in any case", () => {
    expect(hit("you are a CUNT")).toBe("cunt");
    expect(hit("Kill Yourself please")).toBe("kill yourself");
    expect(hit("go kill   yourself")).toBe("kill yourself");
  });

  it("finds a plural and punctuation around the term", () => {
    expect(hit("such faggots.")).toBe("faggot");
    expect(hit("(porn)")).toBe("porn");
    expect(hit("kys!!!")).toBe("kys");
    expect(hit("ok, kys, bye")).toBe("kys");
  });

  it("catches leetspeak", () => {
    expect(hit("n1gger")).toBe("nigger");
    expect(hit("cvnt")).toBeNull(); // v is not a leet letter
    expect(hit("p0rn")).toBe("porn");
    expect(hit("f@gg0t")).toBe("faggot");
    expect(hit("r4p3")).toBe("rape");
    expect(hit("k1ll y0urs3lf")).toBe("kill yourself");
    expect(hit("i'll k!ll you")).toBe("ill kill you");
    expect(hit("fa66ot")).toBeNull();
  });

  it("maps 1 to either i or l", () => {
    expect(findBannedTerm("k1ll", ["kill"])).toBe("kill");
    expect(findBannedTerm("k1ll", ["kail"])).toBeNull();
    expect(findBannedTerm("1diot", ["idiot"])).toBe("idiot");
  });

  it("catches stretched letters", () => {
    expect(hit("niiiigger")).toBe("nigger");
    expect(hit("niggggger")).toBe("nigger");
    expect(hit("cuuuunt")).toBe("cunt");
    expect(hit("kysssss")).toBe("kys");
    expect(hit("kiiiill yoooourself")).toBe("kill yourself");
  });

  it("catches accents and compatibility forms", () => {
    expect(hit("cúnt")).toBe("cunt");
    expect(hit("pörn")).toBe("porn");
    expect(hit("ｋｙｓ")).toBe("kys"); // full-width
    expect(hit("fággót")).toBe("faggot");
  });

  it("catches zero-width characters and punctuation inside a word", () => {
    expect(hit("cu\u200Bnt")).toBe("cunt");
    expect(hit("po\u00ADrn")).toBe("porn");
    expect(hit("c.u.n.t")).toBe("cunt");
    expect(hit("n i g g e r")).toBe("nigger");
    expect(hit("k-y-s")).toBe("kys");
  });

  it("handles apostrophes in phrases", () => {
    expect(hit("I'll kill you")).toBe("ill kill you");
    expect(hit("I’ll kill you")).toBe("ill kill you");
  });

  it("catches doubled and single letters against the normalized list", () => {
    expect(hit("niger")).toBe("nigger");
    expect(hit("cunnt")).toBe("cunt");
    expect(hit("kil yourself")).toBe("kill yourself");
    expect(hit("kiill yoourself")).toBe("kill yourself");
    expect(findBannedTerm("pooorn", ["porn"])).toBe("porn");
    expect(findBannedTerm("faget", ["fagget"])).toBe("fagget");
  });

  it("folds Turkish dotless and dotted i", () => {
    expect(hit("kıll yourself")).toBe("kill yourself");
    expect(hit("PORN")).toBe("porn");
    expect(findBannedTerm("İdiot ıdiot", ["idiot"])).toBe("idiot");
    expect(findBannedTerm("İDİOT", ["idiot"])).toBe("idiot");
    expect(normalizeTerm("Kıll")).toBe("kill");
  });

  it("matches phrases across punctuation and newlines", () => {
    expect(hit("kill\nyourself")).toBe("kill yourself");
    expect(hit("blow-job")).toBe("blow job");
  });

  it("matches a phrase whose words are disguised", () => {
    expect(hit("BL0W J0B")).toBe("blow job");
  });
});

describe("findBannedTerm: no false positives", () => {
  it("is not fooled by words that contain a term (Scunthorpe problem)", () => {
    for (const text of ["Scunthorpe", "assassin", "class", "classic", "grape", "drape", "therapist", "therapists",
      "shitake mushrooms", "Essex", "cocktail", "peacock", "pawn", "skyscraper", "ukyskys", "good", "book", "cocktail", "grape", "Bookkeeper", "Hello", "Mississippi", "success", "balloon"]) {
      expect(hit(text), text).toBeNull();
    }
  });

  it("lets ordinary fart stories through", () => {
    for (const text of [
      "Silent but deadly in the elevator",
      "Beans for lunch, regret for dinner",
      "My dog blamed me and honestly he is right",
      "This one could kill a plant",
      "I will not be yourself today",
      "Kill the lights, it is bad in here",
      "yourself kill",
      "It was 3 am, 5 beans, 7 dwarfs, 1 big regret!",
      "Ha! Wow!!! Yes!",
      "keys and kayak",
    ]) {
      expect(hit(text), text).toBeNull();
    }
  });

  it("does not join ordinary single letters into a term", () => {
    expect(hit("plan a b c d")).toBeNull();
    expect(hit("a b")).toBeNull();
    expect(hit("x x")).toBeNull();
  });

  it("needs the whole phrase in order", () => {
    expect(hit("kill")).toBeNull();
    expect(hit("blow")).toBeNull();
    expect(hit("blow the job")).toBeNull();
  });

  it("returns null for empty text or an empty list", () => {
    expect(hit("")).toBeNull();
    expect(hit("   ")).toBeNull();
    expect(findBannedTerm("cunt", [])).toBeNull();
    expect(findBannedTerm("cunt", ["", "  "])).toBeNull();
  });
});

describe("normalizeTerm", () => {
  it("lowercases, strips accents and apostrophes, and collapses separators", () => {
    expect(normalizeTerm("  I'll   KILL-you ")).toBe("ill kill you");
    expect(normalizeTerm("Café")).toBe("cafe");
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
