import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, Timestamp, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { OFFICIAL_AUTHOR_ID } from "../../src/lib/official";
import { handlePruneRegionCounts } from "../../src/triggers/regionCountPrune";
import { handleRegionCountWritten } from "../../src/triggers/regionCountWritten";

// Admin SDK against the Firestore emulator (FIRESTORE_EMULATOR_HOST is set by `firebase emulators:exec`).
let app: App;
let db: Firestore;

const NOW = Date.parse("2026-12-10T12:00:00Z");
const DAY = 24 * 60 * 60 * 1000;

beforeAll(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
  app = initializeApp({ projectId: "demo-fartmap" }, "region-counts-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});
beforeEach(async () => {
  for (const collection of ["function_runs", "region_counts"]) {
    await db.recursiveDelete(db.collection(collection));
  }
});

const fart = (overrides: Record<string, unknown> = {}) => ({
  author_user_id: "alice", visibility_mode: "PUBLIC", is_hidden: false, is_removed: false,
  coarse_location_key: "sxk97b", created_at: Timestamp.fromMillis(NOW - 60_000), ...overrides,
});
const days = async (cell: string) => (await db.doc(`region_counts/${cell}`).get()).data()?.days;

describe("onFartWrittenRegionCount (explore-map decision 13)", () => {
  it("counts a new public fart in its geohash-3 and geohash-4 cells, with the cell fields", async () => {
    expect(await handleRegionCountWritten(db, "e1", "f1", undefined, fart(), NOW)).toBe("ran");
    expect(await handleRegionCountWritten(db, "e2", "f2", undefined, fart(), NOW)).toBe("ran");

    expect(await days("sxk")).toEqual({ "2026-12-10": 2 });
    expect(await days("sxk9")).toEqual({ "2026-12-10": 2 });
    const doc = (await db.doc("region_counts/sxk9").get()).data()!;
    expect(doc).toMatchObject({ level: 4, cell: "sxk9" });
    expect(typeof doc.center_lat).toBe("number");
  });

  it("applies a redelivered event once", async () => {
    await handleRegionCountWritten(db, "e1", "f1", undefined, fart(), NOW);
    expect(await handleRegionCountWritten(db, "e1", "f1", undefined, fart(), NOW)).toBe("skipped");
    expect(await days("sxk9")).toEqual({ "2026-12-10": 1 });
  });

  it("takes a fart off when it is hidden, removed or made private", async () => {
    for (const [i, change] of [{ is_hidden: true }, { is_removed: true }, { visibility_mode: "PRIVATE" }].entries()) {
      await handleRegionCountWritten(db, `add-${i}`, `f${i}`, undefined, fart(), NOW);
      await handleRegionCountWritten(db, `chg-${i}`, `f${i}`, fart(), fart(change), NOW);
    }
    expect(await days("sxk9")).toEqual({ "2026-12-10": 0 });

    // The prune job then drops the zero day and the empty cells.
    await handlePruneRegionCounts(db, NOW);
    expect((await db.doc("region_counts/sxk9").get()).exists).toBe(false);
  });

  it("never counts official markers or non-public farts, and writes nothing for them", async () => {
    expect(await handleRegionCountWritten(db, "o1", "official_x", undefined,
      fart({ is_official: true, author_user_id: OFFICIAL_AUTHOR_ID }), NOW)).toBe("unchanged");
    expect(await handleRegionCountWritten(db, "p1", "f1", undefined, fart({ visibility_mode: "FOLLOWERS" }), NOW))
      .toBe("unchanged");
    expect((await db.collection("region_counts").get()).empty).toBe(true);
  });
});

describe("pruneRegionCounts", () => {
  it("drops old and non-positive days and deletes cells left empty", async () => {
    await db.doc("region_counts/sxk9").set({ level: 4, cell: "sxk9", days: { "2026-12-01": 5, "2026-12-09": 2, "2026-12-10": 0 } });
    await db.doc("region_counts/sxk").set({ level: 3, cell: "sxk", days: { "2026-11-30": 1 } });
    await db.doc("region_counts/u33").set({ level: 3, cell: "u33", days: {} });

    expect(await handlePruneRegionCounts(db, NOW)).toEqual({ updated: 1, deleted: 2 });

    expect(await days("sxk9")).toEqual({ "2026-12-09": 2 });
    expect((await db.doc("region_counts/sxk").get()).exists).toBe(false);
    expect((await db.doc("region_counts/u33").get()).exists).toBe(false);
  });

  it("pages through more cells than one page holds", async () => {
    const batch = db.batch();
    for (let i = 0; i < 320; i++) {
      batch.set(db.doc(`region_counts/c${String(i).padStart(3, "0")}`), { days: { [new Date(NOW - 10 * DAY).toISOString().slice(0, 10)]: 1 } });
    }
    await batch.commit();
    expect(await handlePruneRegionCounts(db, NOW)).toEqual({ updated: 0, deleted: 320 });
  });
});
