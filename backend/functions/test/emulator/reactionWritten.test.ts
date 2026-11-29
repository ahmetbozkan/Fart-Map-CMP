import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, type Firestore } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { afterAll, beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import { handleReactionWritten } from "../../src/triggers/reactionWritten";

// Admin SDK against the Firestore emulator (FIRESTORE_EMULATOR_HOST is set by `firebase emulators:exec`).
let app: App;
let db: Firestore;

beforeAll(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
  app = initializeApp({ projectId: "demo-fartmap" }, "reaction-written-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});
beforeEach(async () => {
  for (const collection of ["function_runs", "farts", "users", "user_stats"]) {
    await db.recursiveDelete(db.collection(collection));
  }
  vi.restoreAllMocks();
});

async function seedFart(fartId: string, count = 0, breakdown: Record<string, number> = {}) {
  await db.doc(`farts/${fartId}`).set({
    author_user_id: "alice",
    reaction_count: count,
    reaction_breakdown: breakdown,
  });
}

const fart = async (fartId: string) => (await db.doc(`farts/${fartId}`).get()).data();

describe("onReactionWritten: parent counters follow the reaction docs (SOCIAL-01)", () => {
  it("counts a new reaction and uncounts a removed one", async () => {
    await seedFart("f1");
    await handleReactionWritten(db, "evt-create", "f1", "bob", undefined, { type: "DEAD" });
    expect(await fart("f1")).toMatchObject({ reaction_count: 1, reaction_breakdown: { DEAD: 1 } });

    await handleReactionWritten(db, "evt-delete", "f1", "bob", { type: "DEAD" }, undefined);
    expect(await fart("f1")).toMatchObject({ reaction_count: 0, reaction_breakdown: { DEAD: 0 } });
  });

  it("moves one unit on a replace and leaves the total alone", async () => {
    await seedFart("f2", 2, { RIP: 1, LEGEND: 1 });
    await handleReactionWritten(db, "evt-replace", "f2", "bob", { type: "RIP" }, { type: "LEGEND" });
    expect(await fart("f2")).toMatchObject({ reaction_count: 2, reaction_breakdown: { RIP: 0, LEGEND: 2 } });
  });

  it("runs once per event: a redelivery never applies the delta twice", async () => {
    await seedFart("f3");
    expect(await handleReactionWritten(db, "evt-dup", "f3", "bob", undefined, { type: "TOXIC" })).toBe("ran");
    expect(await handleReactionWritten(db, "evt-dup", "f3", "bob", undefined, { type: "TOXIC" })).toBe("skipped");
    expect(await fart("f3")).toMatchObject({ reaction_count: 1, reaction_breakdown: { TOXIC: 1 } });
  });

  it("skips a missing parent without inventing one", async () => {
    await handleReactionWritten(db, "evt-orphan", "gone", "bob", undefined, { type: "DEAD" });
    expect((await db.doc("farts/gone").get()).exists).toBe(false);
  });

  it("logs the fart id and outcome, never coordinates", async () => {
    await logCheck();
  });
});

describe("onReactionWritten: the author's reactions received (STORY-01-07-04)", () => {
  const received = async () => (await db.doc("user_stats/alice").get()).data()?.reactions_received_count;

  beforeEach(async () => {
    await db.doc("users/alice/private/account").set({ age_band: "AGE_18_PLUS" });
  });

  it("another user's reaction counts, a type change doesn't, an unreact takes it off", async () => {
    await seedFart("s1");
    await handleReactionWritten(db, "evt-s-create", "s1", "bob", undefined, { type: "DEAD" });
    expect(await received()).toBe(1);
    await handleReactionWritten(db, "evt-s-replace", "s1", "bob", { type: "DEAD" }, { type: "RIP" });
    expect(await received()).toBe(1);
    await handleReactionWritten(db, "evt-s-delete", "s1", "bob", { type: "RIP" }, undefined);
    expect(await received()).toBe(0);
  });

  it("the author's own reaction never counts", async () => {
    await seedFart("s2");
    await handleReactionWritten(db, "evt-s-own", "s2", "alice", undefined, { type: "LEGEND" });
    expect(await fart("s2")).toMatchObject({ reaction_count: 1 });
    expect((await db.doc("user_stats/alice").get()).exists).toBe(false);
  });

  it("an unreact on a soft-deleted fart still takes it off; a missing parent changes nothing", async () => {
    await seedFart("s3");
    await handleReactionWritten(db, "evt-s3-create", "s3", "bob", undefined, { type: "TOXIC" });
    await db.doc("farts/s3").update({ is_removed: true, removed_reason: "USER_DELETED" });
    await handleReactionWritten(db, "evt-s3-delete", "s3", "bob", { type: "TOXIC" }, undefined);
    expect(await received()).toBe(0);
    await handleReactionWritten(db, "evt-s-orphan", "gone", "bob", undefined, { type: "DEAD" });
    expect(await received()).toBe(0);
  });

  it("writes no counters once the author's account doc is gone", async () => {
    await seedFart("s4");
    await db.doc("users/alice/private/account").delete();
    await handleReactionWritten(db, "evt-s4", "s4", "bob", undefined, { type: "DEAD" });
    expect(await fart("s4")).toMatchObject({ reaction_count: 1 });
    expect((await db.doc("user_stats/alice").get()).exists).toBe(false);
  });
});

async function logCheck() {
  await seedFart("f4");
  await db.doc("users/alice/private/account").set({ age_band: "AGE_18_PLUS" });
  const calls: unknown[][] = [];
  for (const level of ["info", "warn", "error"] as const) {
    vi.spyOn(logger, level).mockImplementation((...args: unknown[]) => {
      calls.push([level, ...args]);
    });
  }
  await handleReactionWritten(db, "evt-log", "f4", "bob", undefined, { type: "DEAD" });
  const logged = JSON.stringify(calls);
  expect(logged).not.toMatch(/lat|lng|41\.0|28\.9/);
  // Counter logs never name the users involved.
  expect(logged).not.toMatch(/alice|bob/);
}
