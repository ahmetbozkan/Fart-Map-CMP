import { FieldValue, type Firestore } from "firebase-admin/firestore";
import { runOnce, triggerKey } from "../lib/idempotency";
import { logInfo } from "../lib/log";
import { regionCellFields, regionDeltas, type FartFields } from "../lib/regionCounts";

/**
 * Handler behind `onFartWrittenRegionCount` (explore-map decision 13): keeps `region_counts/{cell}` per-day counts
 * equal to the countable farts in each geohash-3 and geohash-4 cell. One rule covers every write: −1 where the doc
 * counted before, +1 where it counts after (`lib/regionCounts.ts`).
 *
 * - Increments merge into the day key, so concurrent farts never lose a count; `runOnce` keyed on the event keeps a
 *   redelivery from applying a delta twice. A write failure propagates and the trigger (`retry: true`) retries.
 * - [nowMs] is the event time, so a retry decides the same day window as the first delivery (a retry hours later
 *   may skip a day that just left the window; the prune job drops that day anyway).
 * - Logs carry the fart id and the number of cells touched, never coordinates or uids.
 */
export async function handleRegionCountWritten(
  db: Firestore,
  eventId: string,
  fartId: string,
  before: FartFields,
  after: FartFields,
  nowMs: number,
): Promise<"ran" | "skipped" | "unchanged"> {
  const deltas = regionDeltas(before, after, nowMs);
  if (deltas.size === 0) return "unchanged";
  const result = await runOnce(db, triggerKey("onFartWrittenRegionCount", eventId), async () => {
    const batch = db.batch();
    for (const [cell, days] of deltas) {
      const increments: Record<string, FieldValue> = {};
      for (const [day, delta] of days) increments[day] = FieldValue.increment(delta);
      batch.set(
        db.collection("region_counts").doc(cell),
        { ...regionCellFields(cell), days: increments, updated_at: FieldValue.serverTimestamp() },
        { merge: true },
      );
    }
    await batch.commit();
  });
  logInfo("onFartWrittenRegionCount_done", { fartId, result, cells: deltas.size });
  return result;
}
