import { FieldValue, type DocumentData, type Firestore } from "firebase-admin/firestore";
import { runOnce, triggerKey } from "../lib/idempotency";
import { logInfo } from "../lib/log";

/**
 * `public_stats/{uid}` (other-profiles decision 16, DataContracts §3.1b): the part of `user_stats` any signed-in user may
 * read on a profile. It counts every fart, PRIVATE included (owner decision 2026-12-17). `reactions_received_count`,
 * `days_active_count`, `last_active_day` and the country list stay owner-only.
 */
export const PUBLIC_STATS_FIELDS = [
  "current_streak", "best_streak", "last_streak_day", "fart_count", "country_count",
] as const;

export type PublicStatsOutcome = "copied" | "deleted" | "unchanged" | "skipped_event" | "skipped_duplicate";

const count = (value: unknown): number => (typeof value === "number" && Number.isFinite(value) && value > 0 ? value : 0);

/**
 * The public copy of [stats] for [uid]: every field present (missing counters read as 0, a missing streak day as null),
 * so a client can always decode it. Null when there is no `user_stats` doc. Without `updated_at`, which the write adds.
 */
export function publicStatsProjection(uid: string, stats: DocumentData | undefined): Record<string, unknown> | null {
  if (stats === undefined) return null;
  const day = stats.last_streak_day;
  return {
    user_id: uid,
    current_streak: count(stats.current_streak),
    best_streak: count(stats.best_streak),
    last_streak_day: typeof day === "string" && /^\d{4}-\d{2}-\d{2}$/.test(day) ? day : null,
    fart_count: count(stats.fart_count),
    country_count: count(stats.country_count),
  };
}

const sameCopy = (a: Record<string, unknown> | null, b: Record<string, unknown> | null): boolean =>
  JSON.stringify(a) === JSON.stringify(b);

/** [projection] differs from what [current] (the stored `public_stats` doc) holds, ignoring `updated_at`. */
function differs(projection: Record<string, unknown>, current: DocumentData | undefined): boolean {
  return current === undefined || Object.entries(projection).some(([key, value]) => current[key] !== value);
}

/**
 * Handler behind `onUserStatsWritten`: mirrors `user_stats/{uid}` into `public_stats/{uid}`, and deletes the copy when
 * the counters are deleted. It copies from the live `user_stats` doc, not the event payload, so an event delivered out
 * of order still leaves the newest values; a write that changes no copied field does nothing (the counters change on
 * every reaction, the copy doesn't). A copy is idempotent by nature; `runOnce` only spares the redelivery's reads.
 * Logs carry the outcome only, never the uid.
 */
export async function handleUserStatsWritten(
  db: Firestore,
  eventId: string,
  uid: string,
  before: DocumentData | undefined,
  after: DocumentData | undefined,
): Promise<PublicStatsOutcome> {
  if (uid === "") return "skipped_event";
  if (sameCopy(publicStatsProjection(uid, before), publicStatsProjection(uid, after))) return "skipped_event";

  let outcome: PublicStatsOutcome = "skipped_duplicate";
  await runOnce(db, triggerKey("onUserStatsWritten", eventId), async () => {
    const publicRef = db.doc(`public_stats/${uid}`);
    const [stats, current] = await Promise.all([db.doc(`user_stats/${uid}`).get(), publicRef.get()]);
    const projection = publicStatsProjection(uid, stats.data());
    if (projection === null) {
      if (current.exists) await publicRef.delete();
      outcome = current.exists ? "deleted" : "unchanged";
    } else if (differs(projection, current.data())) {
      await publicRef.set({ ...projection, updated_at: FieldValue.serverTimestamp() });
      outcome = "copied";
    } else {
      outcome = "unchanged";
    }
  });
  logInfo("onUserStatsWritten_done", { outcome });
  return outcome;
}

/** Copies every existing `user_stats` doc into `public_stats` (dev backfill, DataContracts §3.1b). Returns how many. */
export async function backfillPublicStats(db: Firestore): Promise<number> {
  let written = 0;
  for (const doc of (await db.collection("user_stats").get()).docs) {
    const projection = publicStatsProjection(doc.id, doc.data());
    if (projection === null) continue;
    await db.doc(`public_stats/${doc.id}`).set({ ...projection, updated_at: FieldValue.serverTimestamp() });
    written += 1;
  }
  return written;
}
