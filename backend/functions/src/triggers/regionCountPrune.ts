import { FieldPath, FieldValue, type DocumentReference, type Firestore } from "firebase-admin/firestore";
import { logInfo } from "../lib/log";
import { staleDays } from "../lib/regionCounts";

const PAGE_SIZE = 300;

/**
 * Handler behind the daily `pruneRegionCounts` job (explore-map decision 13): drops day keys that left the window
 * or are no longer positive, and deletes a `region_counts` doc with no days left. Pages through the whole
 * collection by id: there is one doc per active geohash-3/4 cell, a few thousand at most, so a full pass stays cheap.
 *
 * - Idempotent by construction (it only deletes what is stale), so a rerun or an overlapping run is harmless.
 * - Every write carries a last-update precondition, so an increment that lands between the read and the write is
 *   never lost; such a doc (or one already deleted) is skipped and pruned another day.
 * - Any other failure propagates; the next day's run finishes the job, and the client ignores days outside its
 *   window meanwhile.
 * - Logs counts only.
 */
export async function handlePruneRegionCounts(db: Firestore, nowMs: number): Promise<{ updated: number; deleted: number }> {
  let updated = 0;
  let deleted = 0;
  let last: string | undefined;
  for (;;) {
    let query = db.collection("region_counts").orderBy(FieldPath.documentId()).limit(PAGE_SIZE);
    if (last !== undefined) query = query.startAfter(last);
    const page = await query.get();
    if (page.empty) break;
    for (const doc of page.docs) {
      const days = doc.get("days") as Record<string, unknown> | undefined;
      const stale = staleDays(days, nowMs);
      if (stale.length === Object.keys(days ?? {}).length) {
        // Only if untouched since read: a fart counted in between keeps its doc (and is pruned another day).
        if (await ifUnchanged(doc.ref, () => doc.ref.delete({ lastUpdateTime: doc.updateTime }))) deleted++;
        continue;
      }
      if (stale.length === 0) continue;
      const [first, ...rest] = stale.map((day) => new FieldPath("days", day));
      const removals = rest.flatMap((path) => [path, FieldValue.delete()]);
      if (await ifUnchanged(doc.ref, () =>
        doc.ref.update(first, FieldValue.delete(), ...removals, { lastUpdateTime: doc.updateTime }))) updated++;
    }
    last = page.docs[page.docs.length - 1].id;
    if (page.size < PAGE_SIZE) break;
  }
  logInfo("pruneRegionCounts_done", { updated, deleted });
  return { updated, deleted };
}

/** Firestore's NOT_FOUND and FAILED_PRECONDITION: the doc was deleted or changed after it was read. */
const SKIPPABLE = new Set([5, 9]);

/** Runs one preconditioned write; a doc that changed since it was read is skipped (pruned another day). */
async function ifUnchanged(ref: DocumentReference, write: () => Promise<unknown>): Promise<boolean> {
  try {
    await write();
    return true;
  } catch (error) {
    if (SKIPPABLE.has((error as { code?: unknown }).code as number)) {
      logInfo("pruneRegionCounts_kept", { cell: ref.id });
      return false;
    }
    throw error;
  }
}
