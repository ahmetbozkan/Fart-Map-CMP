import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { Timestamp, getFirestore, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { followPaths, handleBlockCreated } from "../../src/triggers/blockCreated";
import { DECLINE_WINDOW_MS, handleSweepFollowDeclines } from "../../src/triggers/followDeclineSweep";
import { followDelta, handleFollowWritten } from "../../src/triggers/followWritten";

// Admin SDK against the Firestore emulator (FIRESTORE_EMULATOR_HOST is set by `firebase emulators:exec`).
let app: App;
let db: Firestore;

beforeAll(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
  app = initializeApp({ projectId: "demo-fartmap" }, "follows-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});
beforeEach(async () => {
  for (const name of ["function_runs", "users", "follow_relationships", "follow_declines"]) {
    await db.recursiveDelete(db.collection(name));
  }
  for (const uid of ["alice", "bob"]) {
    await db.doc(`users/${uid}`).set({ user_id: uid, follower_count: 0, following_count: 0 });
  }
});

const counts = async (uid: string) => {
  const data = (await db.doc(`users/${uid}`).get()).data();
  return { followers: data?.follower_count, following: data?.following_count };
};
const edge = (status: string) => ({ from_user_id: "alice", to_user_id: "bob", status });

describe("followDelta", () => {
  it("counts only APPROVED edges", () => {
    expect(followDelta(undefined, edge("APPROVED"))).toBe(1);
    expect(followDelta(undefined, edge("PENDING"))).toBe(0);
    expect(followDelta(edge("PENDING"), edge("APPROVED"))).toBe(1);
    expect(followDelta(edge("APPROVED"), undefined)).toBe(-1);
    expect(followDelta(edge("PENDING"), undefined)).toBe(0);
    expect(followDelta(edge("APPROVED"), edge("APPROVED"))).toBe(0);
  });
});

describe("onFollowWritten: server-kept counts (follow-graph decision 8)", () => {
  it("counts a follow on both sides and uncounts an unfollow", async () => {
    await handleFollowWritten(db, "evt-1", undefined, edge("APPROVED"));
    expect(await counts("alice")).toEqual({ followers: 0, following: 1 });
    expect(await counts("bob")).toEqual({ followers: 1, following: 0 });

    await handleFollowWritten(db, "evt-2", edge("APPROVED"), undefined);
    expect(await counts("alice")).toEqual({ followers: 0, following: 0 });
    expect(await counts("bob")).toEqual({ followers: 0, following: 0 });
  });

  it("doesn't count a pending request, counts it once approved", async () => {
    await handleFollowWritten(db, "evt-p", undefined, edge("PENDING"));
    expect(await counts("bob")).toEqual({ followers: 0, following: 0 });
    await handleFollowWritten(db, "evt-a", edge("PENDING"), edge("APPROVED"));
    expect(await counts("bob")).toEqual({ followers: 1, following: 0 });
  });

  it("runs once per event", async () => {
    expect(await handleFollowWritten(db, "evt-dup", undefined, edge("APPROVED"))).toBe("ran");
    expect(await handleFollowWritten(db, "evt-dup", undefined, edge("APPROVED"))).toBe("skipped");
    expect(await counts("bob")).toEqual({ followers: 1, following: 0 });
  });

  it("never recreates a deleted profile, and still corrects the other side", async () => {
    await db.doc("users/bob").set({ user_id: "bob", follower_count: 1, following_count: 0 });
    await db.doc("users/alice").delete();
    await handleFollowWritten(db, "evt-gone", edge("APPROVED"), undefined);
    expect((await db.doc("users/alice").get()).exists).toBe(false);
    expect(await counts("bob")).toEqual({ followers: 0, following: 0 });
  });

  it("skips writes that change no count without claiming a run", async () => {
    expect(await handleFollowWritten(db, "evt-pending", undefined, edge("PENDING"))).toBe("skipped");
    expect((await db.doc("function_runs/onFollowWritten:evt-pending").get()).exists).toBe(false);
  });

  it("an approval clears an earlier decline of the pair; a cancel keeps it", async () => {
    await db.doc("follow_declines/alice_bob").set({ from_user_id: "alice", to_user_id: "bob", declined_at: 1 });
    await handleFollowWritten(db, "evt-cancel", edge("PENDING"), undefined);
    expect((await db.doc("follow_declines/alice_bob").get()).exists).toBe(true);
    await handleFollowWritten(db, "evt-approve", edge("PENDING"), edge("APPROVED"));
    expect((await db.doc("follow_declines/alice_bob").get()).exists).toBe(false);
  });

  it("ignores an edge without ids", async () => {
    await handleFollowWritten(db, "evt-bad", undefined, { status: "APPROVED" });
    expect(await counts("bob")).toEqual({ followers: 0, following: 0 });
  });
});

describe("onBlockCreated: a block removes follows both ways (follow-graph decision 4)", () => {
  it("deletes edges and decline markers in both directions, and nothing else", async () => {
    for (const path of followPaths("alice", "bob")) await db.doc(path).set({ status: "APPROVED" });
    await db.doc("follow_relationships/alice_carol").set({ status: "APPROVED" });

    await handleBlockCreated(db, "evt-block", { blocker_id: "bob", blocked_id: "alice" });

    for (const path of followPaths("alice", "bob")) expect((await db.doc(path).get()).exists).toBe(false);
    expect((await db.doc("follow_relationships/alice_carol").get()).exists).toBe(true);
  });

  it("is harmless with nothing to delete, a redelivery or a malformed block", async () => {
    expect(await handleBlockCreated(db, "evt-none", { blocker_id: "bob", blocked_id: "alice" })).toBe("ran");
    expect(await handleBlockCreated(db, "evt-none", { blocker_id: "bob", blocked_id: "alice" })).toBe("skipped");
    expect(await handleBlockCreated(db, "evt-bad", { blocker_id: "bob" })).toBe("ran");
  });
});

describe("sweepFollowDeclines: a decline resets after 7 days (follow-graph decision 3)", () => {
  const NOW = Date.parse("2026-12-15T12:00:00Z");
  const at = (ms: number) => Timestamp.fromMillis(ms);
  const exists = async (path: string) => (await db.doc(path).get()).exists;

  it("clears due markers with their pending request, keeps fresh ones and approved requests", async () => {
    // Due, still pending: both go.
    await db.doc("follow_declines/t1_t2").set({ from_user_id: "t1", to_user_id: "t2", declined_at: at(NOW - DECLINE_WINDOW_MS) });
    await db.doc("follow_relationships/t1_t2").set({ from_user_id: "t1", to_user_id: "t2", status: "PENDING" });
    // Due, approved since: the marker goes, the follow stays.
    await db.doc("follow_declines/t3_t2").set({ from_user_id: "t3", to_user_id: "t2", declined_at: at(NOW - DECLINE_WINDOW_MS - 1) });
    await db.doc("follow_relationships/t3_t2").set({ from_user_id: "t3", to_user_id: "t2", status: "APPROVED" });
    // Due, request already cancelled: the marker goes.
    await db.doc("follow_declines/t4_t2").set({ from_user_id: "t4", to_user_id: "t2", declined_at: at(NOW - DECLINE_WINDOW_MS - 5) });
    // Not due yet: everything stays.
    await db.doc("follow_declines/t5_t2").set({ from_user_id: "t5", to_user_id: "t2", declined_at: at(NOW - DECLINE_WINDOW_MS + 1) });
    await db.doc("follow_relationships/t5_t2").set({ from_user_id: "t5", to_user_id: "t2", status: "PENDING" });

    expect(await handleSweepFollowDeclines(db, NOW)).toEqual({ markers: 3, requests: 1 });

    expect(await exists("follow_declines/t1_t2")).toBe(false);
    expect(await exists("follow_relationships/t1_t2")).toBe(false);
    expect(await exists("follow_declines/t3_t2")).toBe(false);
    expect(await exists("follow_relationships/t3_t2")).toBe(true);
    expect(await exists("follow_declines/t4_t2")).toBe(false);
    expect(await exists("follow_declines/t5_t2")).toBe(true);
    expect(await exists("follow_relationships/t5_t2")).toBe(true);

    expect(await handleSweepFollowDeclines(db, NOW)).toEqual({ markers: 0, requests: 0 });
  });
});
