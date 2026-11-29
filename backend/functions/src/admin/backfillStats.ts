// Recomputes every user's activity counters (`user_stats`, STORY-01-07-04) from their farts and reactions. Not
// exported from index.ts, so it is never deployed. Run by the owner once after the dev deploy, with Application
// Default Credentials, while nobody is logging:
//   gcloud auth application-default login
//   npm run backfill:stats -- --project fart-map-dev
// Only fart-map-dev, or demo-* with the emulator running, is accepted (prod has no users yet). Logs counts only.
import { initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { logError, logInfo } from "../lib/log";
import { assertEmulatorForDemo, assertSeedTarget } from "./starterCatalog";
import { parseSeedArgs } from "./seedArgs";
import { backfillAllUserStats } from "./userStatsBackfill";

async function main(): Promise<void> {
  const projectId = assertSeedTarget(parseSeedArgs(process.argv.slice(2)).project, "backfill:stats");
  assertEmulatorForDemo(projectId);
  const db = getFirestore(initializeApp({ projectId }));
  const users = await backfillAllUserStats(db);
  logInfo("user_stats_backfilled", { project: projectId, users });
}

main().catch((error: unknown) => {
  logError("user_stats_backfill_failed", { message: error instanceof Error ? error.message : String(error) });
  process.exitCode = 1;
});
