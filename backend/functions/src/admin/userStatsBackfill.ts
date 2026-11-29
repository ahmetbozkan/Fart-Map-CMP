import { FieldValue, Timestamp, type Firestore } from "firebase-admin/firestore";
import { REACTION_TYPES } from "../triggers/reactionWritten";
import { utcDay } from "../lib/userStats";

/** The counters recomputed for one user; numbers only, safe to log. */
export interface RecomputedStats {
  fart_count: number;
  reactions_received_count: number;
  days_active_count: number;
  last_active_day: string | null;
}

/**
 * Recomputes [uid]'s `user_stats` from source (STORY-01-07-04): farts logged = the user's farts not removed;
 * reactions received = other users' reactions of a known type on the user's farts (removed ones included, like the
 * trigger); days active = distinct UTC days of the user's farts' `created_at`. Overwrites the doc. A repair and
 * backfill tool for dev data; run it when nobody is logging, since it doesn't coordinate with the live triggers.
 */
export async function recomputeUserStats(db: Firestore, uid: string): Promise<RecomputedStats> {
  const farts = await db.collection("farts").where("author_user_id", "==", uid).get();
  let fartCount = 0;
  let reactions = 0;
  const days = new Set<string>();
  for (const fart of farts.docs) {
    const data = fart.data();
    if (data.is_removed !== true) fartCount += 1;
    const created = data.created_at;
    if (created instanceof Timestamp) days.add(utcDay(created.toMillis()));
    const received = await fart.ref.collection("reactions")
      .where("type", "in", [...REACTION_TYPES])
      .get();
    reactions += received.docs.filter((reaction) => reaction.data().user_id !== uid).length;
  }
  const sortedDays = [...days].sort();
  const stats: RecomputedStats = {
    fart_count: fartCount,
    reactions_received_count: reactions,
    days_active_count: sortedDays.length,
    last_active_day: sortedDays.at(-1) ?? null,
  };
  await db.doc(`user_stats/${uid}`).set({ user_id: uid, ...stats, updated_at: FieldValue.serverTimestamp() });
  return stats;
}

/**
 * Recomputes the stats of every user who passed the age gate (has `users/{uid}/private/account`, the same guard the
 * triggers use). `listDocuments` also finds users whose public profile doc is missing. Returns how many were written.
 */
export async function backfillAllUserStats(db: Firestore): Promise<number> {
  let written = 0;
  for (const userRef of await db.collection("users").listDocuments()) {
    const account = await userRef.collection("private").doc("account").get();
    if (!account.exists) continue;
    await recomputeUserStats(db, userRef.id);
    written += 1;
  }
  return written;
}
