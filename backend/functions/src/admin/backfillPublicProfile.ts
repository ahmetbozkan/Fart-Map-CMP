// Fills `public_stats` from every `user_stats` doc and `follow_gates` from every account doc (other-profiles decisions
// 16 and 17) for users who existed before the triggers. Not exported from index.ts, so it is never deployed. Run by the
// owner once after the dev deploy, with Application Default Credentials:
//   gcloud auth application-default login
//   npm run backfill:publicProfile -- --project fart-map-dev
// Only fart-map-dev, or demo-* with the emulator running (prod has no users yet). Logs counts only.
import { initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { logError, logInfo } from "../lib/log";
import { backfillFollowGates } from "../triggers/followGate";
import { backfillPublicStats } from "../triggers/publicStats";
import { parseSeedArgs } from "./seedArgs";
import { assertEmulatorForDemo, assertSeedTarget } from "./starterCatalog";

async function main(): Promise<void> {
  const projectId = assertSeedTarget(parseSeedArgs(process.argv.slice(2)).project, "backfill:publicProfile");
  assertEmulatorForDemo(projectId);
  const db = getFirestore(initializeApp({ projectId }));
  const publicStats = await backfillPublicStats(db);
  const followGates = await backfillFollowGates(db);
  logInfo("public_profile_backfilled", { project: projectId, publicStats, followGates });
}

main().catch((error: unknown) => {
  logError("public_profile_backfill_failed", { message: error instanceof Error ? error.message : String(error) });
  process.exitCode = 1;
});
