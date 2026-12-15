import { FieldValue, type Firestore } from "firebase-admin/firestore";
import { findBannedTerm } from "../lib/bannedTerms";
import { loadBundledBannedTerms, type BannedTermsFile } from "../lib/bannedTermsList";
import { generateDisplayName } from "../lib/displayNames";
import { runOnce, triggerKey } from "../lib/idempotency";
import { logError, logInfo } from "../lib/log";
import { loadBannedTerms } from "./fartBannedTerm";

/** The fields of a profile doc this handler looks at. */
export type ProfileNameFields = { display_name?: unknown } | undefined;

export type ProfileNameOutcome = "reset" | "clean" | "skipped_event" | "skipped_missing" | "skipped_unavailable" |
  "skipped_duplicate";

/**
 * Handler behind `onProfileNameWritten` (my-profile edit-profile decision 7). Display names are public, so the server is
 * the gate: when a profile is created or its `display_name` changes and the name holds a banned term, the name is
 * swapped for a generated one and the owner-only `private/account.name_reset_notice` is set, in one transaction.
 * - The app checks the same list first; this catches a list updated server-side or a modified client.
 * - The generated name re-fires this trigger and passes.
 * - Neither the name nor the matched term is stored or logged; logs carry the outcome only (no uid).
 */
/** Generated names are checked too, so a list change can never make the reset loop (the reset re-fires this trigger). */
const GENERATE_ATTEMPTS = 20;

function cleanGeneratedName(terms: readonly string[], generate: () => string): string {
  for (let attempt = 0; attempt < GENERATE_ATTEMPTS; attempt++) {
    const name = generate();
    if (findBannedTerm(name, terms) === null) return name;
  }
  throw new Error("no_clean_generated_name");
}

export async function handleProfileName(
  db: Firestore,
  eventId: string,
  uid: string,
  before: ProfileNameFields,
  after: ProfileNameFields,
  now: number = Date.now(),
  loadBundled: () => BannedTermsFile = loadBundledBannedTerms,
  generate: () => string = generateDisplayName,
): Promise<ProfileNameOutcome> {
  if (after === undefined || (before !== undefined && before.display_name === after.display_name)) {
    return "skipped_event";
  }
  if (typeof after.display_name !== "string" || after.display_name === "") return "clean";
  const name = after.display_name;

  let outcome: ProfileNameOutcome = "skipped_duplicate";
  await runOnce(db, triggerKey("onProfileNameWritten", eventId), async () => {
    const terms = await loadBannedTerms(db, now, loadBundled);
    if (terms === null) {
      logError("banned_terms_unavailable", { operation: "profile_name" });
      outcome = "skipped_unavailable";
      return;
    }
    if (findBannedTerm(name, terms) === null) {
      outcome = "clean";
      return;
    }
    const replacement = cleanGeneratedName(terms, generate);
    const profileRef = db.doc(`users/${uid}`);
    const accountRef = db.doc(`users/${uid}/private/account`);
    outcome = await db.runTransaction(async (tx): Promise<ProfileNameOutcome> => {
      const [profile, account] = await Promise.all([tx.get(profileRef), tx.get(accountRef)]);
      if (!profile.exists) return "skipped_missing";
      // The name may have changed again since the event; judge the stored one.
      const current = profile.data()?.display_name;
      if (typeof current !== "string" || findBannedTerm(current, terms) === null) return "clean";
      tx.update(profileRef, { display_name: replacement, updated_at: FieldValue.serverTimestamp() });
      // Only an existing account doc gets the notice: creating a partial one would block the client's account create
      // (it carries the age band). Without one the name is still reset, just without the notice.
      if (account.exists) tx.update(accountRef, { name_reset_notice: true });
      return "reset";
    });
  });
  logInfo("onProfileNameWritten_done", { outcome });
  return outcome;
}
