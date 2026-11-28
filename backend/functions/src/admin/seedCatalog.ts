// Seeds the cosmetics catalog into a Firebase project: the free starter items (STORY-01-02-02), the paid launch
// items and the packs (STORY-01-06-01). Not exported from index.ts, so it is never deployed. Run by the owner with
// Application Default Credentials:
//   gcloud auth application-default login
//   npm run seed:catalog -- --project fart-map-dev
//   npm run seed:catalog -- --project fart-map-1a558 --confirm-prod   (prod: only once purchases ship, OwnerTodo C)
// Idempotent: upserts each item and pack by id and leaves every other doc alone; nothing is ever deleted (retire an
// item with is_active: false). Only fart-map-dev, demo-* with the emulator, or prod with --confirm-prod are accepted.
import { initializeApp } from "firebase-admin/app";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { logError, logInfo } from "../lib/log";
import { assertCatalogConsistent, loadLaunchCatalog, packDocs } from "./launchCatalog";
import { parseSeedArgs } from "./seedArgs";
import { assertEmulatorForDemo, assertSeedTarget, catalogDocs, loadStarterCatalog } from "./starterCatalog";

async function main(): Promise<void> {
  const args = parseSeedArgs(process.argv.slice(2));
  const projectId = assertSeedTarget(args.project, "seed:catalog", { allowProd: args.confirmProd });
  assertEmulatorForDemo(projectId);
  const starter = loadStarterCatalog();
  const launch = loadLaunchCatalog();
  assertCatalogConsistent(starter, launch);
  const timestamp = FieldValue.serverTimestamp();
  const docs = {
    ...catalogDocs([...starter, ...launch.items], timestamp),
    ...packDocs(launch.packs, timestamp),
  };
  const db = getFirestore(initializeApp({ projectId }));
  const batch = db.batch(); // one doc per item and pack; a batch holds 500
  for (const [path, data] of Object.entries(docs)) batch.set(db.doc(path), data, { merge: true });
  logInfo("catalog_seed_target", { project: projectId, docs: Object.keys(docs).length });
  await batch.commit();
  logInfo("catalog_seeded", {
    project: projectId,
    items: starter.length + launch.items.length,
    packs: launch.packs.length,
  });
}

main().catch((error: unknown) => {
  logError("catalog_seed_failed", { message: error instanceof Error ? error.message : String(error) });
  process.exitCode = 1;
});
