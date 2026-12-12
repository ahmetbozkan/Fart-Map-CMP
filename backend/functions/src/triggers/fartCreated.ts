import { FieldValue, type DocumentSnapshot, type Firestore } from "firebase-admin/firestore";
import { isOfficialFart } from "../lib/official";
import { runOnce, triggerKey } from "../lib/idempotency";
import { projectPublicLocation } from "../lib/location";
import { logError, logInfo } from "../lib/log";
import { applyStatsDelta, utcDay } from "../lib/userStats";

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
 * (server time, never the client-picked fart time), `days_active_count` +1.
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
  const result = await runOnce(db, triggerKey("onFartCreated", eventId), async () => {
    const fartRef = db.doc(`farts/${fartId}`);
    const [fart, location] = await Promise.all([fartRef.get(), fartRef.collection("private").doc("location").get()]);
    if (!fart.exists) return skipProjection(fartId, "fart_missing");

    await checkProjection(fartId, fart, location);
    // Counted even when already removed (offline log then delete): onFartRemoved takes it off again.
    const author = fart.data()?.author_user_id;
    // An official marker has no account behind its reserved author: no stats doc for it.
    if (typeof author === "string" && !isOfficialFart(fart.data())) {
      await applyStatsDelta(db, author, { farts: 1, activeDay: utcDay(eventTimeMs) });
    }
  });
  logInfo("onFartCreated_done", { fartId, result });
  return result;
}

function skipProjection(fartId: string, reason: SkipReason): void {
  logError("fart_projection_skipped", { fartId, reason });
}

async function checkProjection(fartId: string, fart: DocumentSnapshot, location: DocumentSnapshot): Promise<void> {
  // Log then delete while offline syncs both batches together: onFartRemoved may already have purged the location.
  // A removed fart is no longer shown anywhere, so there is nothing to re-validate (not an error).
  if (fart.data()?.is_removed === true) return logInfo("fart_projection_removed", { fartId });
  if (isOfficialFart(fart.data())) return logInfo("fart_projection_official", { fartId });
  if (!location.exists) return skipProjection(fartId, "location_missing");
  const point = location.data() ?? {};
  if (!validPoint(point)) return skipProjection(fartId, "location_invalid");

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
}
