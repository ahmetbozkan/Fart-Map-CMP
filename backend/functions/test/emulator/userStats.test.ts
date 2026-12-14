import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, Timestamp, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { backfillAllUserStats, recomputeUserStats } from "../../src/admin/userStatsBackfill";
import { projectPublicLocation } from "../../src/lib/location";
import { handleFartCreated } from "../../src/triggers/fartCreated";
import { handleFartRemoved } from "../../src/triggers/fartRemoved";

// Admin SDK against the Firestore emulator (FIRESTORE_EMULATOR_HOST is set by `firebase emulators:exec`).
let app: App;
let db: Firestore;

const DAY_1 = Date.UTC(2026, 10, 28, 9);
const DAY_1_LATE = Date.UTC(2026, 10, 28, 23, 30);
const DAY_2 = Date.UTC(2026, 10, 29, 0, 15);

beforeAll(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
  app = initializeApp({ projectId: "demo-fartmap" }, "user-stats-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});
beforeEach(async () => {
  for (const collection of ["function_runs", "farts", "users", "user_stats"]) {
    await db.recursiveDelete(db.collection(collection));
  }
  await db.doc("users/alice/private/account").set({ age_band: "AGE_18_PLUS" });
});

/** A fart without its private location: the projection check logs and skips, the counting is what's tested. */
async function seedFart(fartId: string, overrides: Record<string, unknown> = {}) {
  await db.doc(`farts/${fartId}`).set({ fart_id: fartId, author_user_id: "alice", is_removed: false, ...overrides });
}

/** A fart with its private location (and optional zone), so the projection and the country run as in production. */
async function seedPlacedFart(fartId: string, point: { lat: number; lng: number }, timeZone?: string) {
  const projected = projectPublicLocation(fartId, point.lat, point.lng);
  await seedFart(fartId, projected);
  await db.doc(`farts/${fartId}/private/location`).set({ ...point, ...(timeZone ? { time_zone: timeZone } : {}) });
}

const PARIS = { lat: 48.8566, lng: 2.3522 };
const BERLIN = { lat: 52.52, lng: 13.405 };
const SIMFEROPOL = { lat: 44.9521, lng: 34.1024 };
const MID_ATLANTIC = { lat: 30, lng: -40 };

const stats = async (uid = "alice") => (await db.doc(`user_stats/${uid}`).get()).data();
const removedFlip = [{ is_removed: false }, { is_removed: true, author_user_id: "alice" }] as const;

describe("user_stats: farts logged and days active (STORY-01-07-04)", () => {
  it("counts a logged fart and its day, and a removal takes the fart off but not the day", async () => {
    await seedFart("f1");
    await handleFartCreated(db, "c1", "f1", DAY_1);
    expect(await stats()).toMatchObject({
      user_id: "alice", fart_count: 1, days_active_count: 1, last_active_day: "2026-11-28", reactions_received_count: 0,
    });

    await handleFartRemoved(db, "r1", "f1", ...removedFlip);
    expect(await stats()).toMatchObject({ fart_count: 0, days_active_count: 1 });
  });

  it("counts a UTC day once, a later day again, and never an earlier day", async () => {
    for (const id of ["a", "b", "c", "d"]) await seedFart(id);
    await handleFartCreated(db, "ca", "a", DAY_1);
    await handleFartCreated(db, "cb", "b", DAY_1_LATE);
    expect(await stats()).toMatchObject({ fart_count: 2, days_active_count: 1 });
    await handleFartCreated(db, "cc", "c", DAY_2);
    expect(await stats()).toMatchObject({ fart_count: 3, days_active_count: 2, last_active_day: "2026-11-29" });
    await handleFartCreated(db, "cd", "d", DAY_1); // a late event for an earlier day
    expect(await stats()).toMatchObject({ fart_count: 4, days_active_count: 2, last_active_day: "2026-11-29" });
  });

  it("a redelivered event counts once", async () => {
    await seedFart("f2");
    expect(await handleFartCreated(db, "dup", "f2", DAY_1)).toBe("ran");
    expect(await handleFartCreated(db, "dup", "f2", DAY_1)).toBe("skipped");
    await handleFartRemoved(db, "dup-r", "f2", ...removedFlip);
    await handleFartRemoved(db, "dup-r", "f2", ...removedFlip);
    expect(await stats()).toMatchObject({ fart_count: 0 });
  });

  it("a fart logged and deleted offline ends at zero, whichever event runs first", async () => {
    await seedFart("f3", { is_removed: true });
    await handleFartRemoved(db, "r3", "f3", ...removedFlip);
    expect((await stats())?.fart_count).toBe(-1); // the client shows max(0, n) meanwhile
    await handleFartCreated(db, "c3", "f3", DAY_1);
    expect(await stats()).toMatchObject({ fart_count: 0, days_active_count: 1 });
  });

  it("counts a fart logged before the public profile exists (only the account doc is needed)", async () => {
    expect((await db.doc("users/alice").get()).exists).toBe(false);
    await seedFart("f4");
    await handleFartCreated(db, "c4", "f4", DAY_1);
    expect((await stats())?.fart_count).toBe(1);
  });

  it("writes nothing once the account doc is gone (no counters after an account deletion)", async () => {
    await db.doc("users/alice/private/account").delete();
    await seedFart("f5");
    await handleFartCreated(db, "c5", "f5", DAY_1);
    await handleFartRemoved(db, "r5", "f5", ...removedFlip);
    expect(await stats()).toBeUndefined();
  });

  it("a removal without an author id writes nothing", async () => {
    await seedFart("f6");
    await handleFartRemoved(db, "r6a", "f6", { is_removed: false }, { is_removed: true });
    await handleFartRemoved(db, "r6b", "f6", { is_removed: false }, { is_removed: true, author_user_id: "" });
    expect(await stats()).toBeUndefined();
  });

  it("a missing fart isn't counted", async () => {
    await handleFartCreated(db, "c7", "gone", DAY_1);
    expect(await stats()).toBeUndefined();
  });
});

describe("user_stats: streak (my-profile decisions 3-5, 16-17)", () => {
  it("starts at 1, keeps a same-day log, extends on the next local day and restarts after a gap, keeping best", async () => {
    for (const id of ["s1", "s2", "s3", "s4", "s5"]) await seedFart(id);
    await handleFartCreated(db, "c1", "s1", DAY_1);
    expect(await stats()).toMatchObject({ current_streak: 1, best_streak: 1, last_streak_day: "2026-11-28" });
    await handleFartCreated(db, "c2", "s2", DAY_1_LATE);
    expect(await stats()).toMatchObject({ current_streak: 1, best_streak: 1 });
    await handleFartCreated(db, "c3", "s3", DAY_2);
    expect(await stats()).toMatchObject({ current_streak: 2, best_streak: 2, last_streak_day: "2026-11-29" });
    await handleFartCreated(db, "c4", "s4", Date.UTC(2026, 11, 2, 12)); // two days missed
    expect(await stats()).toMatchObject({ current_streak: 1, best_streak: 2, last_streak_day: "2026-12-02" });
    await handleFartCreated(db, "c5", "s5", DAY_1); // a late event for an earlier day changes nothing
    expect(await stats()).toMatchObject({ current_streak: 1, best_streak: 2, last_streak_day: "2026-12-02" });
  });

  it("counts the day in the time zone written with the fart (UTC late evening is the next day in Istanbul)", async () => {
    await seedPlacedFart("z1", PARIS);
    await seedPlacedFart("z2", PARIS, "Europe/Istanbul");
    await handleFartCreated(db, "cz1", "z1", DAY_1); // 2026-11-28 in UTC
    await handleFartCreated(db, "cz2", "z2", DAY_1_LATE); // 23:30 UTC = 02:30 on the 29th in Istanbul
    expect(await stats()).toMatchObject({ current_streak: 2, last_streak_day: "2026-11-29", days_active_count: 1 });
  });

  it("dates an offline log by its own time, at most 48 h back (decision 23)", async () => {
    await seedFart("o1", { timestamp_epoch_ms: DAY_1 });
    await seedFart("o2", { timestamp_epoch_ms: DAY_2 - 10 * 86_400_000 }); // absurdly old client time
    await handleFartCreated(db, "co1", "o1", DAY_2 + 86_400_000); // logged on the 28th, synced on the 30th
    expect((await stats())?.last_streak_day).toBe("2026-11-28");
    await handleFartCreated(db, "co2", "o2", DAY_2 + 2 * 86_400_000); // clamped to 48 h before: the 29th
    expect(await stats()).toMatchObject({ current_streak: 2, last_streak_day: "2026-11-29" });
  });

  it("falls back to UTC for an unknown zone", async () => {
    await seedPlacedFart("z3", PARIS, "Mars/Olympus_Mons");
    await handleFartCreated(db, "cz3", "z3", DAY_1_LATE);
    expect((await stats())?.last_streak_day).toBe("2026-11-28");
  });

  it("a removal keeps the streak", async () => {
    await seedFart("s6");
    await handleFartCreated(db, "c6", "s6", DAY_1);
    await handleFartRemoved(db, "r6", "s6", { is_removed: false }, { is_removed: true, author_user_id: "alice" });
    expect(await stats()).toMatchObject({ fart_count: 0, current_streak: 1, best_streak: 1 });
  });
});

describe("user_stats: countries (my-profile decisions 6-7, 18)", () => {
  it("adds a country once, a new one again, nothing at sea or in a disputed area, and keeps it on removal", async () => {
    await seedPlacedFart("p1", PARIS);
    await seedPlacedFart("p2", PARIS);
    await seedPlacedFart("p3", BERLIN);
    await seedPlacedFart("p4", MID_ATLANTIC);
    await seedPlacedFart("p5", SIMFEROPOL);
    await handleFartCreated(db, "cp1", "p1", DAY_1);
    await handleFartCreated(db, "cp2", "p2", DAY_1);
    expect(await stats()).toMatchObject({ countries: ["FR"], country_count: 1 });
    await handleFartCreated(db, "cp3", "p3", DAY_1);
    await handleFartCreated(db, "cp4", "p4", DAY_1);
    await handleFartCreated(db, "cp5", "p5", DAY_1);
    expect(await stats()).toMatchObject({ countries: ["FR", "DE"], country_count: 2, fart_count: 5 });
    await handleFartRemoved(db, "rp3", "p3", { is_removed: false }, { is_removed: true, author_user_id: "alice" });
    expect(await stats()).toMatchObject({ countries: ["FR", "DE"], country_count: 2, fart_count: 4 });
  });

  it("a fart logged then deleted offline still adds its country (removal never takes one back)", async () => {
    const projected = projectPublicLocation("p7", PARIS.lat, PARIS.lng);
    await seedFart("p7", { ...projected, is_removed: true }); // location already purged by onFartRemoved
    await handleFartCreated(db, "cp7", "p7", DAY_1);
    expect(await stats()).toMatchObject({ countries: ["FR"], country_count: 1, current_streak: 1 });
  });

  it("a fart without a private location adds no country (nothing trusted to place it)", async () => {
    await seedFart("p6", { public_lat: PARIS.lat, public_lng: PARIS.lng });
    await handleFartCreated(db, "cp6", "p6", DAY_1);
    const data = await stats();
    expect(data?.fart_count).toBe(1);
    expect(data?.countries).toBeUndefined();
  });
});

describe("recomputeUserStats / backfill (STORY-01-07-04)", () => {
  it("recomputes countries (removed farts included) and the streak in each fart's zone", async () => {
    const paris = projectPublicLocation("k1", PARIS.lat, PARIS.lng);
    const berlin = projectPublicLocation("k2", BERLIN.lat, BERLIN.lng);
    await seedFart("k1", { ...paris, created_at: Timestamp.fromMillis(DAY_1) });
    await seedFart("k2", { ...berlin, created_at: Timestamp.fromMillis(DAY_1_LATE), is_removed: true });
    await db.doc("farts/k2/private/location").set({ ...BERLIN, time_zone: "Europe/Istanbul" });
    const result = await recomputeUserStats(db, "alice");
    expect(result).toMatchObject({
      countries: ["DE", "FR"], country_count: 2, current_streak: 2, best_streak: 2, last_streak_day: "2026-11-29",
    });
  });

  it("recomputes every counter from the user's farts and others' reactions", async () => {
    await seedFart("b1", { created_at: Timestamp.fromMillis(DAY_1) });
    await seedFart("b2", { created_at: Timestamp.fromMillis(DAY_1_LATE) });
    await seedFart("b3", { created_at: Timestamp.fromMillis(DAY_2), is_removed: true });
    await db.doc("farts/other").set({ author_user_id: "bob", created_at: Timestamp.fromMillis(DAY_2) });
    await db.doc("farts/b1/reactions/bob").set({ user_id: "bob", type: "DEAD" });
    await db.doc("farts/b1/reactions/alice").set({ user_id: "alice", type: "LEGEND" }); // own: not counted
    await db.doc("farts/b3/reactions/carol").set({ user_id: "carol", type: "RIP" }); // on a removed fart: counted
    await db.doc("farts/b2/reactions/dave").set({ user_id: "dave", type: "WEIRD" }); // unknown type: not counted
    await db.doc("farts/other/reactions/alice").set({ user_id: "alice", type: "DEAD" }); // given, not received

    const result = await recomputeUserStats(db, "alice");

    const expected = {
      fart_count: 2, reactions_received_count: 2, days_active_count: 2, last_active_day: "2026-11-29",
      current_streak: 2, best_streak: 2, last_streak_day: "2026-11-29", countries: [], country_count: 0,
    };
    expect(result).toEqual(expected);
    expect(await stats()).toMatchObject({ user_id: "alice", ...expected });
  });

  it("backfills every user with an account doc, including one without a public profile, and nobody else", async () => {
    await db.doc("users/bob").set({ display_name: "Bob" });
    await db.doc("users/bob/private/account").set({ age_band: "AGE_13_17" });
    await db.doc("users/carol").set({ display_name: "No age gate yet" });
    await seedFart("x1", { created_at: Timestamp.fromMillis(DAY_1) });

    expect(await backfillAllUserStats(db)).toBe(2);
    expect((await stats("alice"))?.fart_count).toBe(1);
    expect(await stats("bob")).toMatchObject({
      fart_count: 0, days_active_count: 0, last_active_day: null, current_streak: 0, best_streak: 0, country_count: 0,
    });
    expect(await stats("carol")).toBeUndefined();
  });
});
