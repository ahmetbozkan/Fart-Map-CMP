// Seeds the banned-term list into a Firebase project: copies backend/moderation/banned-terms.json (slurs, sexual,
// threats) flattened and normalized to `app_config/banned_terms` { version, terms, updated_at } (log-fart decision 18).
// The app reads it as you type; the onFartBannedTerm trigger reads it server-side (and falls back to the bundled copy
// if the doc is missing). Not exported from index.ts, so it is never deployed. Run by the owner with ADC:
//   gcloud auth application-default login
//   npm run seed:bannedTerms -- --project fart-map-dev
//   npm run seed:bannedTerms -- --project fart-map-1a558 --confirm-prod
// Idempotent: overwrites the one doc. Edit the JSON, review in a PR, seed again: no release needed.
import { initializeApp } from "firebase-admin/app";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { loadBundledBannedTerms } from "../lib/bannedTermsList";
import { logError, logInfo } from "../lib/log";
import { parseSeedArgs } from "./seedArgs";
import { assertEmulatorForDemo, assertSeedTarget } from "./starterCatalog";

async function main(): Promise<void> {
  const args = parseSeedArgs(process.argv.slice(2));
  const projectId = assertSeedTarget(args.project, "seed:bannedTerms", { allowProd: args.confirmProd });
  assertEmulatorForDemo(projectId);
  const list = loadBundledBannedTerms();
  const db = getFirestore(initializeApp({ projectId }));
  await db.doc("app_config/banned_terms").set({
    version: list.version,
    terms: list.terms,
    updated_at: FieldValue.serverTimestamp(),
  });
  logInfo("banned_terms_seeded", { project: projectId, version: list.version, terms: list.terms.length });
}

main().catch((error: unknown) => {
  // Name and code only: a parser or validation message can quote the list.
  const code = (error as { code?: unknown } | null)?.code;
  logError("banned_terms_seed_failed", {
    error: error instanceof Error ? error.name : "unknown",
    code: typeof code === "string" || typeof code === "number" ? code : undefined,
  });
  process.exitCode = 1;
});
