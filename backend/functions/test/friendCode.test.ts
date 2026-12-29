import { describe, expect, it } from "vitest";
import { mayMeet } from "../src/callables/friendCode";
import { findBannedTerm } from "../src/lib/bannedTerms";
import { loadBundledBannedTerms } from "../src/lib/bannedTermsList";
import { ADJECTIVES, NOUNS } from "../src/lib/displayNames";
import {
  FIRST_WORDS, MAX_CODE_INPUT, SECOND_WORDS, TAIL_ALPHABET, generateFriendCode, isNastyTail, parseFriendCode,
} from "../src/lib/friendCode";

describe("friend code words (add-friend decision 5)", () => {
  it("are 100 + 100 distinct plain words, none from the display-name lists", () => {
    expect(new Set(FIRST_WORDS).size).toBe(100);
    expect(new Set(SECOND_WORDS).size).toBe(100);
    const names = new Set([...ADJECTIVES, ...NOUNS].map((word) => word.toUpperCase()));
    for (const word of [...FIRST_WORDS, ...SECOND_WORDS]) {
      expect(word).toMatch(/^[A-Z]{3,8}$/);
      expect(names.has(word), word).toBe(false);
    }
  });

  it("never form a banned term", () => {
    const terms = loadBundledBannedTerms().terms;
    for (const first of FIRST_WORDS) {
      for (const second of SECOND_WORDS) expect(findBannedTerm(`${first} ${second}`, terms)).toBeNull();
    }
  });

  it("read back one way only: no two pairs join to the same letters", () => {
    const joined = new Set(FIRST_WORDS.flatMap((first) => SECOND_WORDS.map((second) => first + second)));
    expect(joined.size).toBe(FIRST_WORDS.length * SECOND_WORDS.length);
  });
});

describe("friend code tail", () => {
  it("has no vowels and no lookalikes", () => {
    expect(TAIL_ALPHABET).not.toMatch(/[AEIOUYLSZ01568]/);
    expect(new Set(TAIL_ALPHABET).size).toBe(TAIL_ALPHABET.length);
  });

  it("refuses nasty readings, digits and V included", () => {
    for (const tail of ["FCK2", "2KKK", "R4P3", "NGG3", "F49X", "CVNT", "P3DR", "J4P2", "CHNK", "J3W2", "V4G2"]) expect(isNastyTail(tail), tail).toBe(true);
    for (const tail of ["7K4Q", "F4RT", "X2H7"]) expect(isNastyTail(tail), tail).toBe(false);
  });

  it("draws again on a nasty tail", () => {
    const at = (tail: string) => [...tail].map((char) => TAIL_ALPHABET.indexOf(char));
    const picks = [...at("FCK2"), ...at("7K4Q"), 0, 0];
    expect(generateFriendCode(() => picks.shift() ?? 0)).toBe("LOUD-TACO-7K4Q");
  });

  it("leaves more than two billion codes", () => {
    const chars = [...TAIL_ALPHABET];
    let tails = 0;
    for (const a of chars) for (const b of chars) for (const c of chars) for (const d of chars) {
      if (!isNastyTail(a + b + c + d)) tails += 1;
    }
    expect(tails * FIRST_WORDS.length * SECOND_WORDS.length).toBeGreaterThan(2_000_000_000);
  });
});

describe("parseFriendCode", () => {
  it("reads every generated code back", () => {
    for (let i = 0; i < 2000; i++) {
      const code = generateFriendCode();
      expect(parseFriendCode(code)).toBe(code);
      expect(parseFriendCode(code.replace(/-/g, "").toLowerCase())).toBe(code);
    }
  });

  it("ignores case, spaces, dashes and dash lookalikes", () => {
    for (const text of ["loud-taco-7k4q", " Loud Taco 7K4Q ", "LOUDTACO7K4Q", "loud – taco – 7k4q", "LOUD_TACO\n7K 4Q"]) {
      expect(parseFriendCode(text), text).toBe("LOUD-TACO-7K4Q");
    }
  });

  it("reads Turkish capital and small I", () => {
    for (const text of ["\u0130cy-sofa-4tr9", "\u0131cy-sofa-4tr9"]) expect(parseFriendCode(text), text).toBe("ICY-SOFA-4TR9");
  });

  it("finds the code inside the whole shared message", () => {
    const message = "I log my farts on Fart Map. Yes, really. Add me: LOUD-TACO-7K4Q\n\n"
      + "Android: https://play.google.com/store/apps/details?id=com.ahmetbozkan.fartmap\n"
      + "iPhone: https://apps.apple.com/app/id1234567890";
    expect(message.length).toBeLessThan(MAX_CODE_INPUT);
    expect(parseFriendCode(message)).toBe("LOUD-TACO-7K4Q");
  });

  it("returns null for anything else", () => {
    for (const text of ["", "hello", "LOUD-TACO", "LOUD-TACO-7K4", "TACO-LOUD-7K4Q", "LOUD-TACO-7K4O"]) {
      expect(parseFriendCode(text), text).toBeNull();
    }
  });
});

describe("mayMeet (ADR-0034)", () => {
  it("lets anyone meet an adult and only a teen meet a teen; unknown bands meet nobody", () => {
    expect(mayMeet("AGE_18_PLUS", "AGE_18_PLUS")).toBe(true);
    expect(mayMeet("AGE_13_17", "AGE_18_PLUS")).toBe(true);
    expect(mayMeet("AGE_13_17", "AGE_13_17")).toBe(true);
    expect(mayMeet("AGE_18_PLUS", "AGE_13_17")).toBe(false);
    for (const band of ["AGE_18_PLUS", "AGE_13_17", undefined, "OTHER"]) {
      expect(mayMeet(band, undefined)).toBe(false);
      expect(mayMeet(undefined, band)).toBe(false);
    }
  });
});
