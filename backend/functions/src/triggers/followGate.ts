import { FieldValue, type DocumentData, type Firestore } from "firebase-admin/firestore";
import { runOnce, triggerKey } from "../lib/idempotency";
import { logInfo } from "../lib/log";

/**
 * `follow_gates/{uid}` (other-profiles decision 17, DataContracts §3.5c): whether a profile can be followed at once
 * (OPEN, an 18+ user) or only by request from a 13–17 user (REQUEST, a 13–17 user). Derived from the owner-only
 * `users/{uid}/private/account.age_band`, which the owner sets once and never changes, so it is written when that doc
 * appears. An unknown or missing band writes nothing: no gate means no Follow button (fail closed).
 */
export type FollowGateMode = "OPEN" | "REQUEST";

export type FollowGateOutcome = "written" | "unchanged" | "skipped_event" | "skipped_unknown_band" |
  "skipped_account_missing" | "skipped_duplicate";

export function followGateMode(ageBand: unknown): FollowGateMode | null {
  if (ageBand === "AGE_18_PLUS") return "OPEN";
  if (ageBand === "AGE_13_17") return "REQUEST";
  return null;
}

/**
 * Handler behind `onAccountWrittenFollowGate` (a write of `users/{uid}/private/account`; [docId] guards against other
 * docs). Acts on create and on any change of the band. It judges the live account doc, so a delete racing the event leaves
 * no gate behind (account deletion removes the gate too).
 */
export async function handleFollowGate(
  db: Firestore,
  eventId: string,
  uid: string,
  docId: string,
  before: DocumentData | undefined,
  after: DocumentData | undefined,
): Promise<FollowGateOutcome> {
  if (docId !== "account" || uid === "" || after === undefined || before?.age_band === after.age_band) {
    return "skipped_event";
  }
  let outcome: FollowGateOutcome = "skipped_duplicate";
  await runOnce(db, triggerKey("onAccountWrittenFollowGate", eventId), async () => {
    outcome = await writeFollowGate(db, uid);
  });
  logInfo("onAccountWrittenFollowGate_done", { outcome });
  return outcome;
}

/** Writes [uid]'s gate from their live account doc. Shared with the backfill. */
export async function writeFollowGate(db: Firestore, uid: string): Promise<FollowGateOutcome> {
  const account = await db.doc(`users/${uid}/private/account`).get();
  if (!account.exists) return "skipped_account_missing";
  const mode = followGateMode(account.data()?.age_band);
  const gateRef = db.doc(`follow_gates/${uid}`);
  if (mode === null) {
    // Fail closed: a band that is no longer known leaves no stale gate behind (rules keep the band immutable, so this
    // is defensive only).
    await gateRef.delete();
    return "skipped_unknown_band";
  }
  if ((await gateRef.get()).data()?.mode === mode) return "unchanged";
  await gateRef.set({ mode, updated_at: FieldValue.serverTimestamp() });
  return "written";
}

/** Writes the gate of every user who passed the age gate (dev backfill). Returns how many gates were written. */
export async function backfillFollowGates(db: Firestore): Promise<number> {
  let written = 0;
  for (const userRef of await db.collection("users").listDocuments()) {
    if (await writeFollowGate(db, userRef.id) === "written") written += 1;
  }
  return written;
}
