import { FieldValue, type Firestore, type Transaction } from "firebase-admin/firestore";
import { logInfo } from "./log";

/**
 * Server-kept activity counters in `user_stats/{uid}` (STORY-01-07-04, ADR-0027; DataContracts §3.1a), plus the daily
 * streak and countries marked (my-profile decisions 3–7, 16–18). Only the fart and reaction triggers write them; the
 * owner reads them on Profile and the map HUD.
 */

/** A change to one user's counters. Zero or missing parts change nothing. */
export interface StatsDelta {
  farts?: number;
  reactionsReceived?: number;
  /** The UTC day (`YYYY-MM-DD`) of a logged fart; counts as a new active day if later than the last one. */
  activeDay?: string;
  /** The user's local day (`YYYY-MM-DD`) of a logged fart: extends, keeps or restarts the streak. */
  streakDay?: string;
  /** ISO alpha-2 code of the country a logged fart is in; added to the set once. */
  country?: string;
}

/** The streak part of `user_stats`. */
export interface Streak {
  current: number;
  best: number;
  lastDay: string | null;
}

const DAY_MS = 86_400_000;

/** The calendar day after [day] (`YYYY-MM-DD`). */
export function nextDay(day: string): string {
  return new Date(Date.parse(`${day}T00:00:00Z`) + DAY_MS).toISOString().slice(0, 10);
}

/**
 * The streak after a log on [day]: the same day changes nothing; the next day extends it; a gap, the first log or an
 * earlier day (out-of-order delivery) restarts it at 1, except that an earlier day never lowers a running streak.
 * Best is the highest ever reached.
 */
export function nextStreak(prev: Streak, day: string): Streak {
  if (prev.lastDay !== null && day <= prev.lastDay) return prev;
  const current = prev.lastDay !== null && nextDay(prev.lastDay) === day ? prev.current + 1 : 1;
  return { current, best: Math.max(prev.best, current), lastDay: day };
}

/** How far before the server saw it a fart's own time may still date its streak day (my-profile decision 23). */
export const STREAK_BACKDATE_MS = 48 * 60 * 60 * 1000;

/**
 * The instant that dates a fart's streak day: its client time (`timestamp_epoch_ms`), so a log made offline counts
 * on the day it was made, clamped to [serverMs − 48 h, serverMs]; the server time when the client time is missing.
 */
export function streakInstant(clientMs: unknown, serverMs: number): number {
  if (typeof clientMs !== "number" || !Number.isFinite(clientMs)) return serverMs;
  return Math.min(serverMs, Math.max(serverMs - STREAK_BACKDATE_MS, clientMs));
}

/** True when [zone] is an IANA timezone this runtime knows. */
export function isValidTimeZone(zone: unknown): zone is string {
  if (typeof zone !== "string" || zone.length === 0 || zone.length > 64) return false;
  try {
    new Intl.DateTimeFormat("en-CA", { timeZone: zone });
    return true;
  } catch {
    // A RangeError means an unknown zone: the caller falls back to UTC.
    return false;
  }
}

/** `YYYY-MM-DD` of [ms] in [zone]; UTC when the zone is missing or unknown. */
export function localDay(ms: number, zone?: unknown): string {
  if (!isValidTimeZone(zone)) return utcDay(ms);
  const parts = new Intl.DateTimeFormat("en-CA", { timeZone: zone, year: "numeric", month: "2-digit", day: "2-digit" })
    .formatToParts(new Date(ms));
  const part = (type: string) => parts.find((p) => p.type === type)?.value ?? "";
  return `${part("year")}-${part("month")}-${part("day")}`;
}

function streakOf(data: Record<string, unknown> | undefined): Streak {
  const num = (v: unknown) => (typeof v === "number" && Number.isFinite(v) && v > 0 ? v : 0);
  const day = data?.last_streak_day;
  return {
    current: num(data?.current_streak),
    best: num(data?.best_streak),
    lastDay: typeof day === "string" && /^\d{4}-\d{2}-\d{2}$/.test(day) ? day : null,
  };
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
  return !delta.farts && !delta.reactionsReceived && delta.activeDay === undefined && delta.streakDay === undefined
    && delta.country === undefined;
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
  if (delta.streakDay !== undefined) {
    const prev = streakOf(stats.data());
    const next = nextStreak(prev, delta.streakDay);
    if (next !== prev) {
      update.current_streak = next.current;
      update.best_streak = next.best;
      update.last_streak_day = next.lastDay;
    }
  }
  if (delta.country !== undefined) {
    const known = stats.data()?.countries;
    const isNew = !(Array.isArray(known) && known.includes(delta.country));
    if (isNew) {
      update.countries = FieldValue.arrayUnion(delta.country);
      update.country_count = FieldValue.increment(1);
    }
  }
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
