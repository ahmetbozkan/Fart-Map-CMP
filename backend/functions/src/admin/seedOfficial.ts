// Seeds "Fart Map Official" landmark markers (ADR-0023 cold start; explore-map decision 12). Not exported from
// index.ts, so it is never deployed. Run by the owner with Application Default Credentials:
//   gcloud auth application-default login
//   npm run seed:official -- --project fart-map-dev --file official/markers.json
//   npm run seed:official -- --project fart-map-dev --remove old-station,closed-bakery
//   add --confirm-prod to write to prod (fart-map-1a558)
// The file format is official/markers.example.json. Upserts farts/official_<slug>: a re-run updates text, position
// and flavor but keeps reactions, reports, moderation and retirement. Markers missing from the file are left alone;
// retire one with --remove (soft removal, OFFICIAL_RETIRED; it stays retired even if its slug is still in the file).
// Logs counts only, never coordinates or text.
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { initializeApp } from "firebase-admin/app";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { logError, logInfo } from "../lib/log";
import {
  officialFartId,
  officialMarkerCreateFields,
  officialMarkerDocs,
  officialRemoval,
  parseOfficialFile,
  parseRemoveSlugs,
} from "./officialMarkers";
import { parseSeedArgs } from "./seedArgs";
import { assertEmulatorForDemo, assertSeedTarget, loadStarterCatalog } from "./starterCatalog";

function arg(argv: string[], name: string): string | undefined {
  const index = argv.indexOf(name);
  const value = index >= 0 ? argv[index + 1] : undefined;
  return value !== undefined && !value.startsWith("--") ? value : undefined;
}

async function main(): Promise<void> {
  const argv = process.argv.slice(2);
  const args = parseSeedArgs(argv);
  const projectId = assertSeedTarget(args.project, "seed:official", { allowProd: args.confirmProd });
  assertEmulatorForDemo(projectId);
  const file = arg(argv, "--file");
  const remove = parseRemoveSlugs(arg(argv, "--remove"));
  if (file === undefined && remove === undefined) throw new Error("seed:official needs --file <path> or --remove <slugs>");
  const markers = file === undefined
    ? undefined
    : parseOfficialFile(JSON.parse(readFileSync(resolve(process.cwd(), file), "utf8")));
  const overlap = (remove ?? []).filter((slug) => markers?.some((m) => m.slug === slug));
  if (overlap.length > 0) throw new Error(`seed:official: in both --file and --remove: ${overlap.join(", ")}`);

  const db = getFirestore(initializeApp({ projectId }));
  const timestamp = FieldValue.serverTimestamp();
  const batch = db.batch();
  let upserted = 0;
  let created = 0;

  if (markers !== undefined) {
    // A free starter avatar: official markers get their own look on the client from `is_official`.
    const avatar = loadStarterCatalog().find((item) => item.type === "AVATAR" && item.is_active);
    if (avatar === undefined) throw new Error("seed:official needs an active starter avatar");
    const docs = officialMarkerDocs(markers, { avatarId: avatar.item_id }, timestamp);
    const refs = Object.keys(docs).map((path) => db.doc(path));
    const existing = await db.getAll(...refs);
    // `official_*` ids are reserved by the rules; a doc there that isn't official is never merged over.
    const foreign = existing.filter((snap) => snap.exists && snap.get("is_official") !== true).map((snap) => snap.id);
    if (foreign.length > 0) throw new Error(`seed:official: not an official marker, left alone: ${foreign.join(", ")}`);
    existing.forEach((snap, index) => {
      const data = docs[refs[index].path];
      const fields = snap.exists ? data : { ...data, ...officialMarkerCreateFields(Date.now(), timestamp) };
      if (!snap.exists) created++;
      batch.set(refs[index], fields, { merge: true });
      upserted++;
    });
  }
  if (remove !== undefined) {
    const targets = await db.getAll(...remove.map((slug) => db.doc(`farts/${officialFartId(slug)}`)));
    const unknown = targets.filter((snap) => !snap.exists || snap.get("is_official") !== true).map((snap) => snap.id);
    if (unknown.length > 0) throw new Error(`seed:official --remove: no official marker ${unknown.join(", ")}`);
  }
  for (const slug of remove ?? []) {
    batch.update(db.doc(`farts/${officialFartId(slug)}`), officialRemoval(timestamp));
  }

  logInfo("official_seed_target", { project: projectId, upserts: upserted, removals: remove?.length ?? 0 });
  await batch.commit();
  logInfo("official_seeded", { project: projectId, upserts: upserted, created, removals: remove?.length ?? 0 });
}

main().catch((error: unknown) => {
  logError("official_seed_failed", { message: error instanceof Error ? error.message : String(error) });
  process.exitCode = 1;
});
