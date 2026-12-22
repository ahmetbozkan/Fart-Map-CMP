import { FieldValue, type DocumentSnapshot, type Firestore } from "firebase-admin/firestore";
import { isOfficialFart } from "../lib/official";
import { runOnce, triggerKey } from "../lib/idempotency";
import { projectPublicLocation } from "../lib/location";
import { logError, logInfo } from "../lib/log";
import { countryAt } from "../lib/countries";
import { consumeUnlockTokens } from "../lib/unlockTokens";
import { applyStatsDelta, localDay, streakInstant, utcDay } from "../lib/userStats";

/** Same tolerance as the Kotlin ↔ TS fuzz vectors (`test/fixtures/location-fuzz-vectors.json`). */
const COORD_EPSILON = 1e-9;

type SkipReason = "fart_missing" | "location_missing" | "location_invalid";

function validPoint(point: { lat?: unknown; lng?: unknown }): point is { lat: number; lng: number } {
  const { lat, lng } = point;
  return typeof lat === "number" && typeof lng === "number"
    && Number.isFinite(lat) && Number.isFinite(lng)
    && lat >= -90 && lat <= 90 && lng >= -180 && lng <= 180;
}

/**
 * Handler behind `onFartCreated`: re-validates the public projection (ADR-0019 §4). The client computes the fuzzed
 * `public_lat`/`public_lng`/`coarse_location_key` at write time; this recomputes them from the owner-only
 * `private/location` (the rules require it in the creating batch) and overwrites the public fields on any mismatch.
 * Then it counts the fart for its author (STORY-01-07-04): `fart_count` +1 and, on a new UTC day of [eventTimeMs]
 * (server time, never the client-picked fart time), `days_active_count` +1; the streak on the author's local day of the
 * fart's own time clamped to the 48 h before the event (an offline log counts on its day, decision 23), in the
 * `time_zone` the app wrote on the private location (UTC when missing or unknown); and the
 * country of the fuzzed public point (my-profile decisions 16–18). Removal never takes the streak or a country back.
 *
 * Before that it uses up the rewarded-ad tokens the fart was written with (lib/unlockTokens.ts, ADR-0017).
 *
 * - Read or write failures propagate: `runOnce` releases the claim and the trigger (deployed with `retry: true`) retries.
 * - A missing fart or a missing/invalid private location can only come from Admin SDK writes; it is logged as an error
 *   and the projection is left alone. A missing fart isn't counted either.
 * - An official landmark marker (`isOfficialFart`, Admin SDK only) keeps its exact point: it marks a place, not a
 *   person, and has no private location (explore-map decision 12).
 * - Logs carry the fart id and outcome only, never coordinates or uids.
 */
export async function handleFartCreated(
  db: Firestore,
  eventId: string,
  fartId: string,
  eventTimeMs: number = Date.now(),
): Promise<"ran" | "skipped"> {
  const fartRef = db.doc(`farts/${fartId}`);
  const [fart, location] = await Promise.all([fartRef.get(), fartRef.collection("private").doc("location").get()]);
  // Outside runOnce because it is idempotent by itself: a redelivery that finds a dead instance's claim is skipped,
  // and the token would otherwise stay usable for the next fart.
  await consumeUnlockTokens(db, fartId, fart.data(), location.data());
  const result = await runOnce(db, triggerKey("onFartCreated", eventId), async () => {
    if (!fart.exists) return skipProjection(fartId, "fart_missing");

    const publicPoint = await checkProjection(fartId, fart, location);
    // Counted even when already removed (offline log then delete): onFartRemoved takes it off again.
    const author = fart.data()?.author_user_id;
    // An official marker has no account behind its reserved author: no stats doc for it.
    if (typeof author === "string" && !isOfficialFart(fart.data())) {
      await applyStatsDelta(db, author, {
        farts: 1,
        activeDay: utcDay(eventTimeMs),
        streakDay: localDay(streakInstant(fart.data()?.timestamp_epoch_ms, eventTimeMs), location.data()?.time_zone),
        country: countryOf(fartId, publicPoint ?? storedPublicPoint(fart)) ?? undefined,
      });
    }
  });
  logInfo("onFartCreated_done", { fartId, result });
  return result;
}

function skipProjection(fartId: string, reason: SkipReason): void {
  logError("fart_projection_skipped", { fartId, reason });
}

/**
 * Re-validates the public projection and returns the fuzzed public point it settled on (for the country), or null when
 * there is none to trust: removed, official, or a missing/invalid private location.
 */
async function checkProjection(
  fartId: string,
  fart: DocumentSnapshot,
  location: DocumentSnapshot,
): Promise<{ lat: number; lng: number } | null> {
  // Log then delete while offline syncs both batches together: onFartRemoved may already have purged the location.
  // A removed fart is no longer shown anywhere, so there is nothing to re-validate (not an error).
  if (fart.data()?.is_removed === true) return noPoint(() => logInfo("fart_projection_removed", { fartId }));
  if (isOfficialFart(fart.data())) return noPoint(() => logInfo("fart_projection_official", { fartId }));
  if (!location.exists) return noPoint(() => skipProjection(fartId, "location_missing"));
  const point = location.data() ?? {};
  if (!validPoint(point)) return noPoint(() => skipProjection(fartId, "location_invalid"));

  const expected = projectPublicLocation(fartId, point.lat, point.lng);
  const stored = fart.data() ?? {};
  const matches = stored.coarse_location_key === expected.coarse_location_key
    && typeof stored.public_lat === "number" && Math.abs(stored.public_lat - expected.public_lat) < COORD_EPSILON
    && typeof stored.public_lng === "number" && Math.abs(stored.public_lng - expected.public_lng) < COORD_EPSILON;

  if (!matches) {
    await fart.ref.update({
      public_lat: expected.public_lat,
      public_lng: expected.public_lng,
      coarse_location_key: expected.coarse_location_key,
      updated_at: FieldValue.serverTimestamp(),
    });
  }
  logInfo("fart_projection_checked", { fartId, corrected: !matches });
  return { lat: expected.public_lat, lng: expected.public_lng };
}

/**
 * The stored fuzzed point, for a fart whose projection wasn't re-checked because it was already removed (offline log
 * then delete): removal never takes a country back (my-profile decision 7). Null for an official marker.
 */
function storedPublicPoint(fart: DocumentSnapshot): { lat: number; lng: number } | null {
  const data = fart.data() ?? {};
  if (data.is_removed !== true || isOfficialFart(data)) return null;
  const point = { lat: data.public_lat, lng: data.public_lng };
  return validPoint(point) ? point : null;
}

/**
 * The country is a nice-to-have: a lookup failure (a broken borders file in a bad deploy) is logged and the fart is
 * counted without one, rather than failing the trigger and blocking every counter on retries that can't help.
 */
function countryOf(fartId: string, point: { lat: number; lng: number } | null): string | null {
  if (point === null) return null;
  try {
    return countryAt(point.lat, point.lng);
  } catch (error) {
    logError("country_lookup_failed", { fartId, error: error instanceof Error ? error.name : "unknown" });
    return null;
  }
}

function noPoint(log: () => void): null {
  log();
  return null;
}
