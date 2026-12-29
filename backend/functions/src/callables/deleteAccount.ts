import { Timestamp, type BulkWriter, type DocumentReference, type Firestore, type Query } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { errorCode } from "../lib/errors";
import { logError, logInfo } from "../lib/log";
import { friendCodeRefs } from "./friendCode";

/**
 * `deleteAccount` callable (STORY-01-07-03, PRIV-03 baseline, App Store 5.1.1(v)). Deletes the caller's Fart Map data,
 * schedules one more data pass for after every ID token of theirs has expired (`account_deletions/{uid}` + TTL →
 * `onAccountDeletionExpired`), then deletes their Firebase Auth user. Takes no input; only `request.auth.uid` is used.
 *
 * Every collection that holds per-user data must be listed in [deleteUserData] (DataContracts.md "Account deletion").
 */

/** How long after the deletion the sweep may run: above the one-hour ID token lifetime. */
export const SWEEP_DELAY_MS = 2 * 60 * 60 * 1000;

/** Documents removed per step; numbers only, safe to log. */
export interface DeletionCounts {
  farts: number;
  reactions: number;
  blocks: number;
  follows: number;
  reports: number;
  monetization: number;
  profile: number;
}

/**
 * Deletes everything Fart Map stores about [uid] (STORY-01-07-03 Decisions): the user's farts with their
 * subcollections, the user's reactions on other farts (`onReactionWritten` then fixes those counts), blocks in both
 * directions, follows and follow requests in both directions with their decline markers (`onFollowWritten` then fixes
 * the other side's counts, follow-graph decision 8), the reports the user filed, entitlements and unlock tokens, the
 * profile with its subcollections, the activity counters (`user_stats`, STORY-01-07-04) and their public copy
 * (`public_stats`), the follow signal (`follow_gates`, other-profiles decisions 16, 17, 20), and the friend code with
 * its limit counters (add-friend decision 16).
 * Reports others filed about the user's farts stay. Idempotent: a second run finds nothing and returns zeros.
 * Any failed delete fails the whole pass (after the rest has been attempted), so a partial pass is never "done".
 */
export async function deleteUserData(db: Firestore, uid: string): Promise<DeletionCounts> {
  const writer = db.bulkWriter();
  const pending: Promise<Outcome>[] = [];
  // A handler is attached at once, so a delete that fails while a later query runs is never an unhandled rejection.
  const track = (promise: Promise<unknown>) => pending.push(outcomeOf(promise));
  const del = (ref: DocumentReference) => track(writer.delete(ref));
  const deleteTree = (ref: DocumentReference) => track(db.recursiveDelete(ref, writer));
  try {
    const farts = await refs(db.collection("farts").where("author_user_id", "==", uid));
    farts.forEach(deleteTree);
    // After the user's own farts, so only reactions on other people's farts are left to find.
    await settle(writer, pending);

    const reactions = await refs(db.collectionGroup("reactions").where("user_id", "==", uid));
    reactions.forEach(del);
    const blocks = [
      ...await refs(db.collection("blocks").where("blocker_id", "==", uid)),
      ...await refs(db.collection("blocks").where("blocked_id", "==", uid)),
    ];
    blocks.forEach(del);
    const follows = [
      ...await refs(db.collection("follow_relationships").where("from_user_id", "==", uid)),
      ...await refs(db.collection("follow_relationships").where("to_user_id", "==", uid)),
      ...await refs(db.collection("follow_declines").where("from_user_id", "==", uid)),
      ...await refs(db.collection("follow_declines").where("to_user_id", "==", uid)),
    ];
    follows.forEach(del);
    const reports = await refs(db.collection("moderation_reports").where("reporter_user_id", "==", uid));
    reports.forEach(del);
    // `rewarded_unlocks/{uid}` is only a path to its tokens (no doc of its own), so the tokens are counted.
    const monetization = await existing([db.doc(`user_entitlements/${uid}`)])
      + (await refs(db.collection(`rewarded_unlocks/${uid}/tokens`))).length;
    del(db.doc(`user_entitlements/${uid}`));
    deleteTree(db.doc(`rewarded_unlocks/${uid}`));
    await settle(writer, pending);

    // The profile last: while anything above fails, the user can still sign in and retry.
    const profile = await existing([db.doc(`users/${uid}`)]);
    deleteTree(db.doc(`users/${uid}`));
    await settle(writer, pending);
    // The counters after the profile tree: once `private/account` is gone no trigger writes them again
    // (lib/userStats.ts), so a counter write racing this pass can't leave a stray doc behind.
    // `public_stats` (its copy) and `follow_gates` (the follow signal) go with them; the trigger that mirrors the
    // counters deletes the copy again, which is harmless.
    // The friend code is found only now for the same reason: its callables need `private/account`, so none is handed
    // out after this query.
    const derived = [
      db.doc(`user_stats/${uid}`), db.doc(`public_stats/${uid}`), db.doc(`follow_gates/${uid}`),
      ...await friendCodeRefs(db, uid),
    ];
    const stats = await existing(derived);
    derived.forEach(del);
    await settle(writer, pending);

    return {
      farts: farts.length,
      reactions: reactions.length,
      blocks: blocks.length,
      follows: follows.length,
      reports: reports.length,
      monetization,
      profile: profile + stats,
    };
  } finally {
    await writer.close().catch((error: unknown) => logError("delete_user_data_close_failed", { code: errorCode(error) }));
  }
}

async function refs(query: Query): Promise<DocumentReference[]> {
  return (await query.select().get()).docs.map((doc) => doc.ref);
}

async function existing(docs: DocumentReference[]): Promise<number> {
  const snaps = await Promise.all(docs.map((doc) => doc.get()));
  return snaps.filter((snap) => snap.exists).length;
}

type Outcome = typeof OK | { error: unknown };
const OK = "ok" as const;

/** Flushes the writer and fails if any queued delete failed. Empties [pending]. */
export async function settle(writer: Pick<BulkWriter, "flush">, pending: Promise<Outcome>[]): Promise<void> {
  await writer.flush();
  const failed = (await Promise.all(pending.splice(0))).filter((outcome) => outcome !== OK);
  if (failed.length > 0) {
    logError("delete_user_data_incomplete", { failed: failed.length, code: errorCode(failed[0].error) });
    throw new Error("data_pass_incomplete");
  }
}

/** Wraps [promise] so it never rejects; exported for the partial-failure test. */
export function outcomeOf(promise: Promise<unknown>): Promise<Outcome> {
  return promise.then(() => OK, (error: unknown) => ({ error }));
}

/** Writes the sweep marker; Firestore TTL deletes it after `expire_at` (firestore.indexes.json). */
export async function scheduleSweep(db: Firestore, uid: string, now: number = Date.now()): Promise<void> {
  await db.doc(`account_deletions/${uid}`).set({ expire_at: Timestamp.fromMillis(now + SWEEP_DELAY_MS) });
}

export interface DeleteDeps {
  deleteData(uid: string): Promise<DeletionCounts>;
  deleteAuthUser(uid: string): Promise<void>;
  scheduleSweep(uid: string): Promise<void>;
}

/**
 * The callable body. Order: data, then the sweep marker, then Auth (STORY-01-07-03 Decisions). Every failure before
 * the Auth delete keeps the Auth user, so the client can retry the whole call; the marker is in place before the Auth
 * user goes, so a deleted account always gets its second pass. A marker left by a failed Auth delete sweeps an account
 * whose owner asked for deletion, which is what they wanted; a retry overwrites it (no trigger). Logs carry counts and
 * error codes only, never the uid.
 */
export async function handleDeleteAccount(
  deps: DeleteDeps,
  auth: { uid: string } | undefined,
): Promise<{ status: "deleted" }> {
  if (!auth?.uid) throw new HttpsError("unauthenticated", "Sign in first.");
  let counts: DeletionCounts;
  try {
    counts = await deps.deleteData(auth.uid);
  } catch (error) {
    logError("delete_account_failed", { stage: "data", code: errorCode(error) });
    throw new HttpsError("internal", "Could not delete the account data.");
  }
  try {
    await deps.scheduleSweep(auth.uid);
  } catch (error) {
    logError("delete_account_failed", { stage: "sweep", code: errorCode(error) });
    throw new HttpsError("internal", "Could not finish deleting the account.");
  }
  try {
    await deps.deleteAuthUser(auth.uid);
  } catch (error) {
    const code = errorCode(error);
    if (code !== "auth/user-not-found") {
      logError("delete_account_failed", { stage: "auth", code });
      throw new HttpsError("internal", "Could not delete the account.");
    }
  }
  logInfo("delete_account_done", { ...counts });
  return { status: "deleted" };
}
