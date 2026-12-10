// Recomputes `region_counts` from the farts themselves (explore-map decision 13). Not exported from index.ts, so it
// is never deployed. Run once after the first deploy of onFartWrittenRegionCount (farts logged before it were never
// counted, so hiding or removing one would drive its day negative), and again any time as a repair:
//   gcloud auth application-default login
//   npm run backfill:regionCounts -- --project fart-map-dev      (prod: add --confirm-prod)
// Run it while nobody is logging: a fart counted by the trigger during the run can be overwritten. Each cell doc is
// replaced with the recomputed days; cells with nothing left are deleted. Logs counts only.
import { initializeApp } from "firebase-admin/app";
import { FieldPath, FieldValue, getFirestore, type Firestore } from "firebase-admin/firestore";
import { logError, logInfo } from "../lib/log";
import { regionCellFields, regionCountsFromFarts, type FartFields } from "../lib/regionCounts";
import { parseSeedArgs } from "./seedArgs";
import { assertEmulatorForDemo, assertSeedTarget } from "./starterCatalog";

const PAGE_SIZE = 500;

/** Every PUBLIC, visible, live fart (the allowed public query shape), paged by id. */
async function publicFarts(db: Firestore): Promise<FartFields[]> {
  const farts: FartFields[] = [];
  let last: string | undefined;
  for (;;) {
    let query = db.collection("farts")
      .where("visibility_mode", "==", "PUBLIC").where("is_hidden", "==", false).where("is_removed", "==", false)
      .orderBy(FieldPath.documentId()).limit(PAGE_SIZE);
    if (last !== undefined) query = query.startAfter(last);
    const page = await query.get();
    farts.push(...page.docs.map((doc) => doc.data()));
    if (page.size < PAGE_SIZE) return farts;
    last = page.docs[page.docs.length - 1].id;
  }
}

async function main(): Promise<void> {
  const args = parseSeedArgs(process.argv.slice(2));
  const projectId = assertSeedTarget(args.project, "backfill:regionCounts", { allowProd: args.confirmProd });
  assertEmulatorForDemo(projectId);
  const db = getFirestore(initializeApp({ projectId }));
  const totals = regionCountsFromFarts(await publicFarts(db), Date.now());
  const existing = (await db.collection("region_counts").select().get()).docs.map((doc) => doc.id);

  const writes: [string, Record<string, unknown> | null][] = [
    ...[...totals].map(([cell, days]): [string, Record<string, unknown>] =>
      [cell, { ...regionCellFields(cell), days: Object.fromEntries(days), updated_at: FieldValue.serverTimestamp() }]),
    ...existing.filter((cell) => !totals.has(cell)).map((cell): [string, null] => [cell, null]),
  ];
  for (let start = 0; start < writes.length; start += PAGE_SIZE) {
    const batch = db.batch();
    for (const [cell, data] of writes.slice(start, start + PAGE_SIZE)) {
      const ref = db.collection("region_counts").doc(cell);
      if (data === null) batch.delete(ref);
      else batch.set(ref, data);
    }
    await batch.commit();
  }
  logInfo("region_counts_backfilled", { project: projectId, cells: totals.size, deleted: writes.length - totals.size });
}

main().catch((error: unknown) => {
  logError("region_counts_backfill_failed", { message: error instanceof Error ? error.message : String(error) });
  process.exitCode = 1;
});
