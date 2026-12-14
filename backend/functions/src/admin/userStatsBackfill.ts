import { FieldValue, Timestamp, type Firestore } from "firebase-admin/firestore";
import { REACTION_TYPES } from "../triggers/reactionWritten";
import { countryAt } from "../lib/countries";
import { localDay, nextStreak, streakInstant, utcDay, type Streak } from "../lib/userStats";

/** The counters recomputed for one user; numbers only, safe to log. */
export interface RecomputedStats {
  fart_count: number;
  reactions_received_count: number;
  days_active_count: number;
  last_active_day: string | null;
  current_streak: number;
  best_streak: number;
  last_streak_day: string | null;
  countries: string[];
  country_count: number;
}

/**
 * Recomputes [uid]'s `user_stats` from source (STORY-01-07-04): farts logged = the user's farts not removed;
 * reactions received = other users' reactions of a known type on the user's farts (removed ones included, like the
 * trigger); days active = distinct UTC days of the user's farts' `created_at`; the streak = the triggers' rule replayed
 * over the local days of `created_at` (each fart's private `time_zone`, UTC when missing); countries = the countries of
 * every fart's fuzzed point, removed ones included (removal never takes one back, my-profile decision 7). Overwrites
 * the doc. A removed fart's private location (and its zone) is already purged, so its day is UTC here: a repair can
 * shift a streak by a day compared with the live trigger. A repair and
 * backfill tool for dev data; run it when nobody is logging, since it doesn't coordinate with the live triggers.
 */
export async function recomputeUserStats(db: Firestore, uid: string): Promise<RecomputedStats> {
  const farts = await db.collection("farts").where("author_user_id", "==", uid).get();
  let fartCount = 0;
  let reactions = 0;
  const days = new Set<string>();
  const localDays = new Set<string>();
  const countries = new Set<string>();
  for (const fart of farts.docs) {
    const data = fart.data();
    if (data.is_removed !== true) fartCount += 1;
    const created = data.created_at;
    if (created instanceof Timestamp) {
      days.add(utcDay(created.toMillis()));
      const zone = (await fart.ref.collection("private").doc("location").get()).data()?.time_zone;
      localDays.add(localDay(streakInstant(data.timestamp_epoch_ms, created.toMillis()), zone));
    }
    if (typeof data.public_lat === "number" && typeof data.public_lng === "number") {
      const code = countryAt(data.public_lat, data.public_lng);
      if (code !== null) countries.add(code);
    }
    const received = await fart.ref.collection("reactions")
      .where("type", "in", [...REACTION_TYPES])
      .get();
    reactions += received.docs.filter((reaction) => reaction.data().user_id !== uid).length;
  }
  const sortedDays = [...days].sort();
  const streak = [...localDays].sort()
    .reduce<Streak>((prev, day) => nextStreak(prev, day), { current: 0, best: 0, lastDay: null });
  const stats: RecomputedStats = {
    fart_count: fartCount,
    reactions_received_count: reactions,
    days_active_count: sortedDays.length,
    last_active_day: sortedDays.at(-1) ?? null,
    current_streak: streak.current,
    best_streak: streak.best,
    last_streak_day: streak.lastDay,
    countries: [...countries].sort(),
    country_count: countries.size,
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
