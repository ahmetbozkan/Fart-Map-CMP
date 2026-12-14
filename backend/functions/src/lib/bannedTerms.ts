/**
 * Banned-term matcher (log-fart decisions 18-19). Pure: no I/O, no logging. The list is flattened, lowercase terms
 * (words or multi-word phrases) as stored in `app_config/banned_terms`; this file also defines how a term is
 * normalized so the seed script and the matcher agree.
 *
 * Matching is by whole token or whole token sequence, never substring, so "Scunthorpe", "assassin" or "class" are
 * safe. Evasions it still catches: case, accents (NFKD, marks stripped), leetspeak (0 1 3 4 5 7 @ $ !), stretched
 * letters ("niiigger"), punctuation or zero-width characters inside a word, a trailing plural "s", and a word spelled
 * out with separators ("n.i.g.g.e.r", "k y s": three or more single letters in a row).
 */

const ZERO_WIDTH = /[\u200B-\u200D\u2060\uFEFF\u00AD]/g;
const COMBINING_MARKS = /\p{M}/gu;
const APOSTROPHES = /['’‘`´]/g;

const LEET: Record<string, string> = { "0": "o", "3": "e", "4": "a", "5": "s", "7": "t", "@": "a", "$": "s", "!": "i" };

/** Lowercase, accents stripped, zero-width and apostrophes removed (so "i'll" is "ill"). */
function fold(text: string): string {
  return text.normalize("NFKD").replace(COMBINING_MARKS, "").replace(ZERO_WIDTH, "").replace(APOSTROPHES, "")
    .replace(/\u0131/g, "i") // Turkish dotless i (İ decomposes to I plus a mark, stripped above)
    .toLowerCase();
}

/** The stored form of a list entry: folded, every other non-alphanumeric run a single space, trimmed. */
export function normalizeTerm(term: string): string {
  return fold(term).replace(/[^\p{L}\p{N}]+/gu, " ").trim();
}

/** Raw tokens of a text: split at everything except letters, digits and the leet symbols @ $ !. */
function rawTokens(text: string): string[] {
  return fold(text).split(/[^\p{L}\p{N}@$!]+/u).filter((token) => token.length > 0);
}

function collapse(value: string, keep: 1 | 2): string {
  return value.replace(/(.)\1{2,}/gu, (_run, char: string) => char.repeat(keep));
}

/** The forms one raw token may stand for. Every form is lowercase letters/digits only. */
function variantsOf(raw: string): Set<string> {
  // A "!" or "$" at the edge is far more often punctuation than a letter: try the token without them too.
  const bases = new Set([raw, raw.replace(/^[!@$]+|[!$]+$/g, "")]);
  const forms = new Set<string>();
  for (const base of bases) {
    if (base === "") continue;
    for (const one of ["i", "l"]) {
      const mapped = [...base].map((char) => (char === "1" ? one : LEET[char] ?? char)).join("").replace(/[^\p{L}\p{N}]/gu, "");
      for (const form of [mapped, collapse(mapped, 1), collapse(mapped, 2)]) {
        forms.add(form);
        if (form.length > 3 && form.endsWith("s")) forms.add(form.slice(0, -1));
        if (form.length > 4 && form.endsWith("es")) forms.add(form.slice(0, -2));
      }
    }
  }
  forms.delete("");
  return forms;
}

/**
 * The comparison key of a word: runs of 2+ equal letters collapse to one ("kill" and "kil" meet), but only when
 * that leaves at least three letters; shorter words ("xxx", "wop") compare exactly so they can't swallow others.
 */
function keyOf(word: string): string {
  const collapsed = word.replace(/(.)\1+/gu, "$1");
  return collapsed.length >= 3 ? collapsed : word;
}

interface Compiled {
  /** Terms by the key of their first word; `keys` are the keys of all words. */
  byFirstWord: Map<string, { keys: string[]; term: string }[]>;
}

const compiledCache = new WeakMap<readonly string[], Compiled>();

function compile(list: readonly string[]): Compiled {
  const cached = compiledCache.get(list);
  if (cached) return cached;
  const byFirstWord: Compiled["byFirstWord"] = new Map();
  for (const entry of list) {
    const term = normalizeTerm(entry);
    if (term === "") continue;
    const keys = term.split(" ").map(keyOf);
    const bucket = byFirstWord.get(keys[0]) ?? [];
    bucket.push({ keys, term });
    byFirstWord.set(keys[0], bucket);
  }
  const compiled = { byFirstWord };
  compiledCache.set(list, compiled);
  return compiled;
}

/**
 * The first list entry found in [text] as a whole word or phrase, or `null`. The returned entry is the normalized
 * term. Callers must not store or log it next to the user's text (Security.md §7).
 */
export function findBannedTerm(text: string, list: readonly string[]): string | null {
  const { byFirstWord } = compile(list);
  if (byFirstWord.size === 0) return null;
  const tokens = rawTokens(text);
  const forms = tokens.map((token) => new Set([...variantsOf(token)].map(keyOf)));

  for (let start = 0; start < forms.length; start++) {
    for (const form of forms[start]) {
      for (const candidate of byFirstWord.get(form) ?? []) {
        const { keys } = candidate;
        if (start + keys.length > forms.length) continue;
        let all = true;
        for (let offset = 1; offset < keys.length && all; offset++) all = forms[start + offset].has(keys[offset]);
        if (all) return candidate.term;
      }
    }
  }
  return findSpelledOut(tokens, byFirstWord);
}

/**
 * "n.i.g.g.e.r" / "k y s": three or more single letters in a row, joined, as one word. Every window of the run is
 * tried, because a real one-letter word may sit in front ("a c.u.n.t"). Runs are capped to bound the work.
 */
function findSpelledOut(tokens: string[], byFirstWord: Compiled["byFirstWord"]): string | null {
  const MAX_RUN = 24;
  const check = (run: string[]): string | null => {
    for (let from = 0; from + 3 <= run.length; from++) {
      for (let to = from + 3; to <= run.length; to++) {
        for (const form of variantsOf(run.slice(from, to).join(""))) {
          const hit = (byFirstWord.get(keyOf(form)) ?? []).find((candidate) => candidate.keys.length === 1);
          if (hit) return hit.term;
        }
      }
    }
    return null;
  };
  let run: string[] = [];
  for (const token of [...tokens, ""]) {
    if ([...token].length === 1 && run.length < MAX_RUN) {
      run.push(token);
      continue;
    }
    const hit = check(run);
    if (hit) return hit;
    run = [...token].length === 1 ? [token] : [];
  }
  return null;
}
