import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import {
  friendFartProjection,
  handleFartWrittenFriends,
  handleFollowWrittenFriends,
} from "../../src/triggers/friendFarts";

// Admin SDK against the Firestore emulator (FIRESTORE_EMULATOR_HOST is set by `firebase emulators:exec`).
let app: App;
let db: Firestore;

beforeAll(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
  app = initializeApp({ projectId: "demo-fartmap" }, "friend-farts-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});
beforeEach(async () => {
  for (const name of ["function_runs", "users", "farts", "follow_relationships"]) {
    await db.recursiveDelete(db.collection(name));
  }
});

const fart = (id: string, overrides: Record<string, unknown> = {}) => ({
  fart_id: id,
  author_user_id: "alice",
  public_lat: 41.01,
  public_lng: 28.97,
  coarse_location_key: "sxk9w2",
  timestamp_epoch_ms: 1_700_000_000_000,
  avatar_id: "avatar-free",
  flavor_level: 3,
  intensity_value: 0.5,
  visibility_mode: "FOLLOWERS",
  description_text: "a story",
  reaction_count: 0,
  reaction_breakdown: {},
  report_count: 0,
  is_hidden: false,
  is_removed: false,
  ...overrides,
});
const follow = (from: string, to: string, status = "APPROVED") => ({ from_user_id: from, to_user_id: to, status });
const copy = (uid: string, fartId: string) => db.doc(`users/${uid}/friend_farts/${fartId}`).get();

/** Stores [after] as the live fart (or deletes it), then runs the handler for the write, as the trigger would. */
async function writeFart(eventId: string, before: Record<string, unknown> | undefined, after: Record<string, unknown> | undefined) {
  if (after === undefined) await db.doc("farts/f1").delete();
  else await db.doc("farts/f1").set(after);
  return handleFartWrittenFriends(db, eventId, "f1", before, after);
}

async function followers(...uids: string[]) {
  for (const uid of uids) await db.doc(`follow_relationships/${uid}_alice`).set(follow(uid, "alice"));
}

describe("friendFartProjection", () => {
  it("copies PUBLIC and FOLLOWERS farts with marker fields only", () => {
    const projected = friendFartProjection(fart("f1"));
    expect(projected).toMatchObject({ fart_id: "f1", visibility_mode: "FOLLOWERS", public_lat: 41.01 });
    expect(projected).not.toHaveProperty("reaction_count");
    expect(projected).not.toHaveProperty("is_hidden");
    expect(friendFartProjection(fart("f1", { visibility_mode: "PUBLIC" }))).not.toBeNull();
  });

  it("drops PRIVATE, unknown visibility, hidden, removed, official and missing farts", () => {
    expect(friendFartProjection(fart("f1", { visibility_mode: "PRIVATE" }))).toBeNull();
    expect(friendFartProjection(fart("f1", { visibility_mode: "FRIENDS" }))).toBeNull();
    expect(friendFartProjection(fart("f1", { is_hidden: true }))).toBeNull();
    expect(friendFartProjection(fart("f1", { is_removed: true }))).toBeNull();
    expect(friendFartProjection(fart("f1", { is_official: true }))).toBeNull();
    expect(friendFartProjection(undefined)).toBeNull();
  });
});

describe("onFartWrittenFriends: fan-out on write (follow-graph decision 11)", () => {
  it("copies a new fart to every active follower, not to pending requesters", async () => {
    await followers("bob", "carol");
    await db.doc("follow_relationships/dave_alice").set(follow("dave", "alice", "PENDING"));
    await writeFart("e1", undefined, fart("f1"));
    expect((await copy("bob", "f1")).data()).toMatchObject({ fart_id: "f1", author_user_id: "alice" });
    expect((await copy("carol", "f1")).exists).toBe(true);
    expect((await copy("dave", "f1")).exists).toBe(false);
  });

  it("ignores writes that change no copied field, such as a reaction count", async () => {
    await followers("bob");
    expect(await writeFart("e2", fart("f1"), fart("f1", { reaction_count: 3 }))).toBe("skipped");
    expect((await copy("bob", "f1")).exists).toBe(false);
  });

  it("rewrites copies when a copied field changes", async () => {
    await followers("bob");
    await writeFart("e3", undefined, fart("f1"));
    await writeFart("e4", fart("f1"), fart("f1", { visibility_mode: "PUBLIC", description_text: "edited" }));
    expect((await copy("bob", "f1")).data()).toMatchObject({ visibility_mode: "PUBLIC", description_text: "edited" });
  });

  it.each([
    ["made PRIVATE", { visibility_mode: "PRIVATE" }],
    ["hidden by moderation", { is_hidden: true }],
    ["deleted by its author", { is_removed: true }],
  ])("deletes every copy when the fart is %s, even a copy held by an ex-follower", async (_name, change) => {
    await followers("bob");
    await writeFart("e5", undefined, fart("f1"));
    await db.doc("users/zed/friend_farts/f1").set(friendFartProjection(fart("f1")) ?? {});
    await writeFart("e6", fart("f1"), fart("f1", change));
    expect((await copy("bob", "f1")).exists).toBe(false);
    expect((await copy("zed", "f1")).exists).toBe(false);
  });

  it("follows the live fart, not the event: a fart made PRIVATE since leaves no copies", async () => {
    await followers("bob");
    await db.doc("users/bob/friend_farts/f1").set(friendFartProjection(fart("f1")) ?? {});
    await db.doc("farts/f1").set(fart("f1", { visibility_mode: "PRIVATE" }));
    // A late event still carrying the PUBLIC version.
    await handleFartWrittenFriends(db, "e8", "f1", undefined, fart("f1", { visibility_mode: "PUBLIC" }));
    expect((await copy("bob", "f1")).exists).toBe(false);
  });

  it("runs once per event", async () => {
    await followers("bob");
    expect(await writeFart("e7", undefined, fart("f1"))).toBe("ran");
    expect(await writeFart("e7", undefined, fart("f1"))).toBe("skipped");
  });
});

describe("onFollowWrittenFriends: backfill and cleanup", () => {
  it("a new follow copies the author's eligible farts only", async () => {
    await db.doc("follow_relationships/bob_alice").set(follow("bob", "alice"));
    await db.doc("farts/f1").set(fart("f1"));
    await db.doc("farts/f2").set(fart("f2", { visibility_mode: "PRIVATE" }));
    await db.doc("farts/f3").set(fart("f3", { is_removed: true }));
    await db.doc("farts/f4").set(fart("f4", { is_hidden: true }));
    await db.doc("farts/x1").set(fart("x1", { author_user_id: "carol" }));

    await handleFollowWrittenFriends(db, "e1", undefined, follow("bob", "alice"));

    const ids = (await db.collection("users/bob/friend_farts").get()).docs.map((doc) => doc.id);
    expect(ids).toEqual(["f1"]);
  });

  it("a late unfollow event after a re-follow keeps the copies (the live edge decides)", async () => {
    await db.doc("follow_relationships/bob_alice").set(follow("bob", "alice"));
    await db.doc("farts/f1").set(fart("f1"));
    await handleFollowWrittenFriends(db, "e9", undefined, follow("bob", "alice"));
    await handleFollowWrittenFriends(db, "e10", follow("bob", "alice"), undefined);
    expect((await copy("bob", "f1")).exists).toBe(true);
  });

  it("a follow that ended before its backfill ran leaves no copies", async () => {
    await db.doc("farts/f1").set(fart("f1"));
    // The approval event arrives after an unfollow already deleted the edge.
    await handleFollowWrittenFriends(db, "e5", undefined, follow("bob", "alice"));
    expect((await db.collection("users/bob/friend_farts").get()).empty).toBe(true);
  });

  it("backfills past PRIVATE and hidden farts", async () => {
    await db.doc("follow_relationships/bob_alice").set(follow("bob", "alice"));
    for (let i = 0; i < 5; i += 1) {
      await db.doc(`farts/p${i}`).set(fart(`p${i}`, { visibility_mode: "PRIVATE", timestamp_epoch_ms: 1_800_000_000_000 + i }));
    }
    await db.doc("farts/h1").set(fart("h1", { is_hidden: true, timestamp_epoch_ms: 1_800_000_000_100 }));
    await db.doc("farts/f1").set(fart("f1", { visibility_mode: "PUBLIC" }));
    await handleFollowWrittenFriends(db, "e6", undefined, follow("bob", "alice"));
    const ids = (await db.collection("users/bob/friend_farts").get()).docs.map((doc) => doc.id);
    expect(ids).toEqual(["f1"]);
  });

  it("a pending request copies nothing; its approval backfills", async () => {
    await db.doc("farts/f1").set(fart("f1"));
    expect(await handleFollowWrittenFriends(db, "e2", undefined, follow("bob", "alice", "PENDING"))).toBe("skipped");
    expect((await copy("bob", "f1")).exists).toBe(false);
    await db.doc("follow_relationships/bob_alice").set(follow("bob", "alice"));
    await handleFollowWrittenFriends(db, "e3", follow("bob", "alice", "PENDING"), follow("bob", "alice"));
    expect((await copy("bob", "f1")).exists).toBe(true);
  });

  it("an ended follow deletes that author's copies and keeps others", async () => {
    await db.doc("users/bob/friend_farts/f1").set({ fart_id: "f1", author_user_id: "alice" });
    await db.doc("users/bob/friend_farts/x1").set({ fart_id: "x1", author_user_id: "carol" });
    await handleFollowWrittenFriends(db, "e4", follow("bob", "alice"), undefined);
    expect((await copy("bob", "f1")).exists).toBe(false);
    expect((await copy("bob", "x1")).exists).toBe(true);
  });
});
