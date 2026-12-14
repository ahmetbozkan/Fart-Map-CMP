import { existsSync, readFileSync } from "node:fs";
import { resolve } from "node:path";
import { normalizeTerm } from "./bannedTerms";

/** The category arrays of `backend/moderation/banned-terms.json`, flattened in this order. */
const CATEGORIES = ["slurs", "sexual", "threats"] as const;

/**
 * Where the list file is. `npm run build` copies it to `lib/banned-terms.json` (the deployed bundle only contains
 * `functions/`); the second path is the source file for tests and ts runs.
 */
const CANDIDATE_PATHS = [
  resolve(__dirname, "../banned-terms.json"),
  resolve(__dirname, "../../../moderation/banned-terms.json"),
];

export interface BannedTermsFile {
  version: number;
  terms: string[];
}

/** Flattens the categorized file into deduplicated normalized terms. Throws on a malformed file (fail the seed). */
export function flattenBannedTerms(file: unknown): BannedTermsFile {
  const parsed = file as Record<string, unknown> | null;
  if (typeof parsed !== "object" || parsed === null || typeof parsed.version !== "number") {
    throw new Error("banned-terms: missing numeric version");
  }
  const terms = new Set<string>();
  for (const category of CATEGORIES) {
    const entries = parsed[category];
    if (!Array.isArray(entries) || entries.some((entry) => typeof entry !== "string")) {
      throw new Error(`banned-terms: ${category} must be an array of strings`);
    }
    for (const entry of entries as string[]) {
      const term = normalizeTerm(entry);
      if (term !== "") terms.add(term);
    }
  }
  return { version: parsed.version, terms: [...terms] };
}

/** The list bundled with the code: the fallback when `app_config/banned_terms` is missing. */
export function loadBundledBannedTerms(): BannedTermsFile {
  const path = CANDIDATE_PATHS.find((candidate) => existsSync(candidate));
  if (!path) throw new Error("banned-terms.json not found next to the functions");
  let parsed: unknown;
  try {
    parsed = JSON.parse(readFileSync(path, "utf8"));
  } catch {
    // Not the parser's message: it can quote part of the file.
    throw new Error("banned-terms.json is not valid JSON");
  }
  return flattenBannedTerms(parsed);
}
