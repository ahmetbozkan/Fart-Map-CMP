import { FieldValue, type Firestore, type Transaction } from "firebase-admin/firestore";
import { logInfo } from "./log";

/**
 * Server-kept activity counters in `user_stats/{uid}` (STORY-01-07-04, Proposed ADR-0027; DataContracts §3.1a).
 * Only the fart and reaction triggers write them; the owner reads them on the Rank tab.
 */

/** A change to one user's counters. Zero or missing parts change nothing. */
export interface StatsDelta {
  farts?: number;
  reactionsReceived?: number;
  /** The UTC day (`YYYY-MM-DD`) of a logged fart; counts as a new active day if later than the last one. */
  activeDay?: string;
}

/** `YYYY-MM-DD` of [ms] in UTC. */
export function utcDay(ms: number): string {
  return new Date(ms).toISOString().slice(0, 10);
}

/** True when [day] is a new active day after [lastDay] (days only move forward). */
export function isNewActiveDay(lastDay: unknown, day: string): boolean {
  return typeof lastDay !== "string" || day > lastDay;
}

function isEmpty(delta: StatsDelta): boolean {
  return !delta.farts && !delta.reactionsReceived && delta.activeDay === undefined;
}

/**
 * Reads what a counter change needs inside [tx] and returns the write to apply once the caller's own writes are
 * queued (a transaction reads everything before it writes). Null when there is nothing to do:
 * - the delta is empty;
 * - `users/{uid}/private/account` is gone: the account was deleted (or never finished the age gate, which no fart
 *   can skip), so no counter doc is re-created after `deleteUserData`.
 * Logs never carry the uid.
 */
export async function prepareStatsUpdate(
  tx: Transaction,
  db: Firestore,
  uid: string,
  delta: StatsDelta,
): Promise<(() => void) | null> {
  if (uid.length === 0 || isEmpty(delta)) return null;
  const statsRef = db.doc(`user_stats/${uid}`);
  const [account, stats] = await Promise.all([tx.get(db.doc(`users/${uid}/private/account`)), tx.get(statsRef)]);
  if (!account.exists) {
    logInfo("user_stats_account_missing", {});
    return null;
  }
  const newDay = delta.activeDay !== undefined && isNewActiveDay(stats.data()?.last_active_day, delta.activeDay);
  const update: Record<string, unknown> = {
    user_id: uid,
    fart_count: FieldValue.increment(delta.farts ?? 0),
    reactions_received_count: FieldValue.increment(delta.reactionsReceived ?? 0),
    days_active_count: FieldValue.increment(newDay ? 1 : 0),
    updated_at: FieldValue.serverTimestamp(),
  };
  if (newDay) update.last_active_day = delta.activeDay;
  return () => tx.set(statsRef, update, { merge: true });
}

/** Applies [delta] to [uid]'s counters in its own transaction. Returns whether anything was written. */
export async function applyStatsDelta(db: Firestore, uid: string, delta: StatsDelta): Promise<boolean> {
  return db.runTransaction(async (tx) => {
    const write = await prepareStatsUpdate(tx, db, uid, delta);
    write?.();
    return write !== null;
  });
}
