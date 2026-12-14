import { FieldValue, type Firestore } from "firebase-admin/firestore";
import { findBannedTerm } from "../lib/bannedTerms";
import { loadBundledBannedTerms, type BannedTermsFile } from "../lib/bannedTermsList";
import { runOnce, triggerKey } from "../lib/idempotency";
import { logError, logInfo } from "../lib/log";
import { BANNED_TERM_REASON, SYSTEM_REPORTER } from "../lib/moderation";
import { isOfficialFart } from "../lib/official";

/** The fields of a fart doc this handler looks at. */
export type BannedTermFartFields = {
  description_text?: unknown;
  is_removed?: unknown;
  is_official?: unknown;
  author_user_id?: unknown;
  visibility_mode?: unknown;
} | undefined;


const LIST_DOC = "app_config/banned_terms";
const LIST_TTL_MS = 5 * 60 * 1000;

let cache: { terms: string[]; loadedAt: number } | undefined;

/** Clears the in-memory list (tests). */
export function resetBannedTermsCache(): void {
  cache = undefined;
}

/**
 * The live list from `app_config/banned_terms` (editable without a release), kept in memory for a few minutes per
 * instance; the bundled copy when the doc is missing or malformed. A read failure propagates so the trigger retries.
 */
export async function loadBannedTerms(
  db: Firestore,
  now: number = Date.now(),
  loadBundled: () => BannedTermsFile = loadBundledBannedTerms,
): Promise<string[] | null> {
  if (cache && now - cache.loadedAt < LIST_TTL_MS) return cache.terms;
  const snap = await db.doc(LIST_DOC).get();
  const stored: unknown = snap.data()?.terms;
  let terms: string[];
  if (Array.isArray(stored) && stored.every((term) => typeof term === "string") && stored.length > 0) {
    terms = stored as string[];
  } else {
    try {
      terms = loadBundled().terms;
    } catch {
      return null; // nothing to check against; not cached, so the next write tries again
    }
  }
  cache = { terms, loadedAt: now };
  return terms;
}

export type BannedTermOutcome = "hidden" | "clean" | "skipped_event" | "skipped_removed" | "skipped_official" |
  "skipped_missing" | "skipped_private" | "skipped_unavailable" | "skipped_duplicate";

/** Only PUBLIC and FOLLOWERS stories are seen by others; PRIVATE and unknown values count as private. */
const isShared = (fart: BannedTermFartFields): boolean =>
  fart?.visibility_mode === "PUBLIC" || fart?.visibility_mode === "FOLLOWERS";

/**
 * Handler behind `onFartBannedTerm` (log-fart decision 19): when a fart is created or its story (`description_text`)
 * changes and the story contains a banned term, hide the fart (`is_hidden`, server-only `hidden_reason`) and file a
 * system moderation report for human review.
 * - Runs when the fart is created, its story changes, or it goes from PRIVATE to shared (then the stored story is
 *   checked). A PRIVATE fart is never hidden or reported: nobody else can read it, and a report would show the text to
 *   moderators.
 * - Skipped: removed farts, official markers (Admin SDK content), deletions, writes that don't touch the story.
 * - The fart update and the report `system_banned_term_{fartId}` are one transaction, and the report is created only
 *   if absent, so a retry or a second matching edit never duplicates or resets it.
 * - Never un-hides: a later edit that removes the term leaves the fart hidden for a human to review.
 * - The matched term is neither stored nor logged; logs carry the fart id and outcome only (never the story, the
 *   author or the reporter id).
 */
export async function handleFartBannedTerm(
  db: Firestore,
  eventId: string,
  fartId: string,
  before: BannedTermFartFields,
  after: BannedTermFartFields,
  now: number = Date.now(),
  loadBundled: () => BannedTermsFile = loadBundledBannedTerms,
): Promise<BannedTermOutcome> {
  const goesShared = before !== undefined && !isShared(before) && isShared(after);
  if (after === undefined || (before !== undefined && before.description_text === after.description_text && !goesShared)) {
    return "skipped_event";
  }
  if (after.is_removed === true) return "skipped_removed";
  if (!isShared(after)) return "skipped_private";
  if (isOfficialFart(after)) return "skipped_official";
  const story = after.description_text;
  if (typeof story !== "string" || story === "") return "clean";

  let outcome: BannedTermOutcome = "skipped_duplicate";
  await runOnce(db, triggerKey("onFartBannedTerm", eventId), async () => {
    const terms = await loadBannedTerms(db, now, loadBundled);
    if (terms === null) {
      // Terminal on purpose: throwing would retry for days without the list becoming available.
      logError("banned_terms_unavailable", { fartId });
      outcome = "skipped_unavailable";
      return;
    }
    if (findBannedTerm(story, terms) === null) {
      outcome = "clean";
      return;
    }
    const fartRef = db.doc(`farts/${fartId}`);
    const reportRef = db.doc(`moderation_reports/system_banned_term_${fartId}`);
    outcome = await db.runTransaction(async (tx): Promise<BannedTermOutcome> => {
      const [fart, report] = await Promise.all([tx.get(fartRef), tx.get(reportRef)]);
      if (!fart.exists) return "skipped_missing";
      const current = fart.data() ?? {};
      if (current.is_removed === true) return "skipped_removed";
      if (!isShared(current)) return "skipped_private";
      // The story may have been edited again since the event; judge the stored one.
      if (typeof current.description_text !== "string" || findBannedTerm(current.description_text, terms) === null) {
        return "clean";
      }
      tx.update(fartRef, { is_hidden: true, hidden_reason: BANNED_TERM_REASON, updated_at: FieldValue.serverTimestamp() });
      if (!report.exists) {
        const reportId = `system_banned_term_${fartId}`;
        tx.create(reportRef, {
          report_id: reportId,
          reporter_user_id: SYSTEM_REPORTER,
          target_type: "FART",
          target_id: fartId,
          reason_code: BANNED_TERM_REASON,
          status: "OPEN",
          created_at: FieldValue.serverTimestamp(),
          updated_at: FieldValue.serverTimestamp(),
        });
      }
      return "hidden";
    });
  });
  logInfo("onFartBannedTerm_done", { fartId, outcome });
  return outcome;
}
