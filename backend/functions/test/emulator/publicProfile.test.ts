import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { backfillFollowGates, followGateMode, handleFollowGate } from "../../src/triggers/followGate";
import { backfillPublicStats, handleUserStatsWritten, publicStatsProjection } from "../../src/triggers/publicStats";

// Admin SDK against the Firestore emulator (FIRESTORE_EMULATOR_HOST is set by `firebase emulators:exec`).
let app: App;
let db: Firestore;

beforeAll(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
  app = initializeApp({ projectId: "demo-fartmap" }, "public-profile-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});
beforeEach(async () => {
  for (const name of ["function_runs", "user_stats", "public_stats", "follow_gates", "users"]) {
    await db.recursiveDelete(db.collection(name));
  }
});

const STATS = {
  user_id: "alice", fart_count: 7, country_count: 2, current_streak: 3, best_streak: 4, last_streak_day: "2026-12-16",
  reactions_received_count: 9, days_active_count: 6, last_active_day: "2026-12-16", countries: ["TR", "DE"],
};
const publicDoc = async (uid = "alice") => (await db.doc(`public_stats/${uid}`).get()).data();

describe("onUserStatsWritten: public_stats copy (decision 16)", () => {
  it("copies exactly the public fields and none of the private ones", async () => {
    await db.doc("user_stats/alice").set(STATS);
    expect(await handleUserStatsWritten(db, "e1", "alice", undefined, STATS)).toBe("copied");
    const copy = await publicDoc();
    expect(copy).toMatchObject({
      user_id: "alice", fart_count: 7, country_count: 2, current_streak: 3, best_streak: 4, last_streak_day: "2026-12-16",
    });
    expect(Object.keys(copy ?? {}).sort()).toEqual([
      "best_streak", "country_count", "current_streak", "fart_count", "last_streak_day", "updated_at", "user_id",
    ]);
  });

  it("fills missing counters with 0 and a missing streak day with null", async () => {
    const sparse = { user_id: "alice", fart_count: 1 };
    await db.doc("user_stats/alice").set(sparse);
    await handleUserStatsWritten(db, "e1", "alice", undefined, sparse);
    expect(await publicDoc()).toMatchObject({
      fart_count: 1, country_count: 0, current_streak: 0, best_streak: 0, last_streak_day: null,
    });
  });

  it("skips a write that changes no copied field and leaves the copy untouched", async () => {
    await db.doc("user_stats/alice").set(STATS);
    await handleUserStatsWritten(db, "e1", "alice", undefined, STATS);
    const first = (await db.doc("public_stats/alice").get()).updateTime;
    const reacted = { ...STATS, reactions_received_count: 10 };
    await db.doc("user_stats/alice").set(reacted);
    expect(await handleUserStatsWritten(db, "e2", "alice", STATS, reacted)).toBe("skipped_event");
    expect((await db.doc("public_stats/alice").get()).updateTime).toEqual(first);
  });

  it("follows a changed copied field", async () => {
    await db.doc("user_stats/alice").set(STATS);
    await handleUserStatsWritten(db, "e1", "alice", undefined, STATS);
    const more = { ...STATS, fart_count: 8 };
    await db.doc("user_stats/alice").set(more);
    expect(await handleUserStatsWritten(db, "e2", "alice", STATS, more)).toBe("copied");
    expect((await publicDoc())?.fart_count).toBe(8);
  });

  it("is idempotent: a redelivered event does nothing", async () => {
    await db.doc("user_stats/alice").set(STATS);
    expect(await handleUserStatsWritten(db, "e1", "alice", undefined, STATS)).toBe("copied");
    expect(await handleUserStatsWritten(db, "e1", "alice", undefined, STATS)).toBe("skipped_duplicate");
  });

  it("copies the live counters, so a late older event can't roll the copy back", async () => {
    await db.doc("user_stats/alice").set({ ...STATS, fart_count: 9 });
    await handleUserStatsWritten(db, "e1", "alice", undefined, { ...STATS, fart_count: 5 });
    expect((await publicDoc())?.fart_count).toBe(9);
  });

  it("deletes the copy when user_stats is deleted, and ignores a delete with no copy", async () => {
    await db.doc("user_stats/alice").set(STATS);
    await handleUserStatsWritten(db, "e1", "alice", undefined, STATS);
    await db.doc("user_stats/alice").delete();
    expect(await handleUserStatsWritten(db, "e2", "alice", STATS, undefined)).toBe("deleted");
    expect(await publicDoc()).toBeUndefined();
    expect(await handleUserStatsWritten(db, "e3", "alice", STATS, undefined)).toBe("unchanged");
  });

  it("projects nothing for a missing doc", () => {
    expect(publicStatsProjection("alice", undefined)).toBeNull();
  });

  it("backfills every existing user_stats doc", async () => {
    await db.doc("user_stats/alice").set(STATS);
    await db.doc("user_stats/bob").set({ user_id: "bob", fart_count: 1 });
    expect(await backfillPublicStats(db)).toBe(2);
    expect((await publicDoc("alice"))?.fart_count).toBe(7);
    expect((await publicDoc("bob"))?.country_count).toBe(0);
  });
});

const gate = async (uid = "alice") => (await db.doc(`follow_gates/${uid}`).get()).data();

describe("onAccountWrittenFollowGate: follow_gates (decision 17)", () => {
  it("writes OPEN for an 18+ account and REQUEST for a 13-17 account", async () => {
    await db.doc("users/alice/private/account").set({ age_band: "AGE_18_PLUS" });
    await db.doc("users/teen/private/account").set({ age_band: "AGE_13_17" });
    expect(await handleFollowGate(db, "e1", "alice", "account", undefined, { age_band: "AGE_18_PLUS" })).toBe("written");
    expect(await handleFollowGate(db, "e2", "teen", "account", undefined, { age_band: "AGE_13_17" })).toBe("written");
    expect(await gate("alice")).toMatchObject({ mode: "OPEN" });
    expect(await gate("teen")).toMatchObject({ mode: "REQUEST" });
    expect(Object.keys((await gate("alice")) ?? {}).sort()).toEqual(["mode", "updated_at"]);
  });

  it("writes nothing for an unknown or missing band (fails closed)", async () => {
    await db.doc("follow_gates/x").set({ mode: "OPEN" }); // a stale gate is removed, never kept
    await db.doc("users/x/private/account").set({ age_band: "AGE_99" });
    expect(await handleFollowGate(db, "e1", "x", "account", undefined, { age_band: "AGE_99" })).toBe("skipped_unknown_band");
    await db.doc("users/y/private/account").set({ is_anonymous: true });
    expect(await handleFollowGate(db, "e2", "y", "account", undefined, { is_anonymous: true })).toBe("skipped_event");
    expect(await gate("x")).toBeUndefined();
    expect(await gate("y")).toBeUndefined();
  });

  it("ignores other private docs, updates that keep the band, and deletes", async () => {
    expect(await handleFollowGate(db, "e1", "alice", "log_guard", undefined, { last_fart_at: 1 })).toBe("skipped_event");
    const same = { age_band: "AGE_18_PLUS" };
    expect(await handleFollowGate(db, "e2", "alice", "account", same, { ...same, is_anonymous: true })).toBe("skipped_event");
    expect(await handleFollowGate(db, "e3", "alice", "account", same, undefined)).toBe("skipped_event");
    expect(await gate()).toBeUndefined();
  });

  it("writes no gate when the account doc is already gone (a deletion won the race)", async () => {
    expect(await handleFollowGate(db, "e1", "alice", "account", undefined, { age_band: "AGE_18_PLUS" }))
      .toBe("skipped_account_missing");
    expect(await gate()).toBeUndefined();
  });

  it("is idempotent: a redelivered event does nothing", async () => {
    await db.doc("users/alice/private/account").set({ age_band: "AGE_18_PLUS" });
    await handleFollowGate(db, "e1", "alice", "account", undefined, { age_band: "AGE_18_PLUS" });
    expect(await handleFollowGate(db, "e1", "alice", "account", undefined, { age_band: "AGE_18_PLUS" }))
      .toBe("skipped_duplicate");
  });

  it("maps the bands", () => {
    expect(followGateMode("AGE_18_PLUS")).toBe("OPEN");
    expect(followGateMode("AGE_13_17")).toBe("REQUEST");
    expect(followGateMode(undefined)).toBeNull();
  });

  it("backfills every account doc with a known band and counts only new gates", async () => {
    await db.doc("users/alice/private/account").set({ age_band: "AGE_18_PLUS" });
    await db.doc("users/teen/private/account").set({ age_band: "AGE_13_17" });
    await db.doc("users/odd/private/account").set({ age_band: "?" });
    await db.doc("users/nobody").set({ display_name: "no account" });
    expect(await backfillFollowGates(db)).toBe(2);
    expect(await gate("teen")).toMatchObject({ mode: "REQUEST" });
    expect(await gate("odd")).toBeUndefined();
    expect(await backfillFollowGates(db)).toBe(0);
  });
});
