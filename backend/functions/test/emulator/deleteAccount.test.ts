import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, Timestamp, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import {
  deleteUserData,
  handleDeleteAccount,
  scheduleSweep,
  SWEEP_DELAY_MS,
} from "../../src/callables/deleteAccount";
import { summarizeAccount } from "../../src/admin/accountByEmail";
import { handleAccountDeletionExpired } from "../../src/triggers/accountDeletionExpired";

// Admin SDK against the Firestore emulator (FIRESTORE_EMULATOR_HOST is set by `firebase emulators:exec`).
let app: App;
let db: Firestore;

const NOW = Timestamp.fromMillis(1_700_000_000_000);
const COLLECTIONS = [
  "farts", "blocks", "follow_relationships", "follow_declines", "moderation_reports", "user_entitlements", "rewarded_unlocks", "users", "account_deletions",
  "function_runs", "user_stats", "public_stats", "follow_gates", "friend_codes", "friend_code_limits",
];

const fart = (id: string, author: string, extra: Record<string, unknown> = {}) => ({
  fart_id: id,
  author_user_id: author,
  public_lat: 41.01,
  public_lng: 28.97,
  coarse_location_key: "sxk9w2",
  visibility_mode: "PUBLIC",
  reaction_count: 0,
  reaction_breakdown: {},
  report_count: 0,
  is_hidden: false,
  is_removed: false,
  created_at: NOW,
  ...extra,
});
const reaction = (fartId: string, uid: string) => ({ fart_id: fartId, user_id: uid, type: "DEAD", created_at: NOW });
const location = { lat: 41.008234, lng: 28.978359, updated_at: NOW };

/** Two users with the same shape of data, cross-linked, plus carol as a bystander. */
async function seedWorld(): Promise<void> {
  const docs: Record<string, Record<string, unknown>> = {
    // Alice's farts: every visibility, one removed, each with its precise location; bob reacted to one.
    "farts/a-public": fart("a-public", "alice"),
    "farts/a-public/private/location": location,
    "farts/a-public/reactions/bob": reaction("a-public", "bob"),
    "farts/a-private": fart("a-private", "alice", { visibility_mode: "PRIVATE" }),
    "farts/a-private/private/location": location,
    "farts/a-removed": fart("a-removed", "alice", { is_removed: true, removed_reason: "USER_DELETED" }),
    "farts/a-removed/private/location": location,
    // Bob's farts: alice and carol reacted to one; reports already counted and hidden on the other.
    "farts/b-public": fart("b-public", "bob", { reaction_count: 2, report_count: 2 }),
    "farts/b-public/private/location": location,
    "farts/b-public/reactions/alice": reaction("b-public", "alice"),
    "farts/b-public/reactions/carol": reaction("b-public", "carol"),
    "farts/b-hidden": fart("b-hidden", "bob", { report_count: 3, is_hidden: true }),
    "farts/b-hidden/private/location": location,
    // Blocks both ways, plus one between other people.
    "blocks/alice_bob": { blocker_id: "alice", blocked_id: "bob", created_at: NOW },
    "blocks/bob_alice": { blocker_id: "bob", blocked_id: "alice", created_at: NOW },
    "blocks/bob_carol": { blocker_id: "bob", blocked_id: "carol", created_at: NOW },
    // Alice follows bob, bob follows alice, carol's request to alice was declined; bob follows carol (stays).
    "follow_relationships/alice_bob": { from_user_id: "alice", to_user_id: "bob", status: "APPROVED" },
    "follow_relationships/bob_alice": { from_user_id: "bob", to_user_id: "alice", status: "APPROVED" },
    "follow_relationships/carol_alice": { from_user_id: "carol", to_user_id: "alice", status: "PENDING" },
    "follow_declines/carol_alice": { from_user_id: "carol", to_user_id: "alice", declined_at: NOW },
    "follow_relationships/bob_carol": { from_user_id: "bob", to_user_id: "carol", status: "APPROVED" },
    // Alice reported bob's fart; carol reported alice's fart (stays: it isn't alice's data).
    "moderation_reports/alice_FART_b-hidden": {
      report_id: "alice_FART_b-hidden", reporter_user_id: "alice", target_type: "FART", target_id: "b-hidden",
    },
    "moderation_reports/carol_FART_a-public": {
      report_id: "carol_FART_a-public", reporter_user_id: "carol", target_type: "FART", target_id: "a-public",
    },
  };
  for (const uid of ["alice", "bob"]) {
    docs[`users/${uid}`] = { user_id: uid, display_name: `Gassy ${uid}`, avatar_id: "avatar-free" };
    docs[`users/${uid}/private/account`] = { age_band: "AGE_18_PLUS", is_anonymous: true, linked_providers: [] };
    docs[`users/${uid}/private/log_guard`] = { last_fart_at: NOW };
    docs[`users/${uid}/private/notification_prefs`] = { reactions: false, updated_at: NOW };
    docs[`users/${uid}/devices/d1`] = { fcm_token: "tok", platform: "ANDROID", updated_at: NOW };
    docs[`user_stats/${uid}`] = { user_id: uid, fart_count: 2, reactions_received_count: 1, days_active_count: 1 };
    docs[`public_stats/${uid}`] = { user_id: uid, fart_count: 2 };
    docs[`follow_gates/${uid}`] = { mode: "OPEN" };
    docs[`user_entitlements/${uid}`] = { user_id: uid, items: {}, premium_active: false };
    docs[`rewarded_unlocks/${uid}/tokens/t1`] = { token_id: "t1", item_id: "sound-paid", issued_at: NOW };
  }
  const batch = db.batch();
  for (const [path, data] of Object.entries(docs)) batch.set(db.doc(path), data);
  await batch.commit();
}

const exists = async (path: string) => (await db.doc(path).get()).exists;

beforeAll(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
  app = initializeApp({ projectId: "demo-fartmap" }, "delete-account-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});
beforeEach(async () => {
  for (const name of COLLECTIONS) await db.recursiveDelete(db.collection(name));
  await seedWorld();
});

describe("summarizeAccount (deletion by email)", () => {
  it("counts only that user's data and changes nothing", async () => {
    expect(await summarizeAccount(db, "alice")).toEqual({ name: "Gassy alice", farts: 3, reactions: 1, follows: 3 });
    expect(await exists("users/alice")).toBe(true);
  });

  it("has no name and no counts once the data is gone", async () => {
    await deleteUserData(db, "alice");
    expect(await summarizeAccount(db, "alice")).toEqual({ name: null, farts: 0, reactions: 0, follows: 0 });
  });
});

describe("deleteUserData", () => {
  it("deletes every doc of the user", async () => {
    const counts = await deleteUserData(db, "alice");

    expect(counts).toEqual({ farts: 3, reactions: 1, blocks: 2, follows: 4, reports: 1, monetization: 2, profile: 4 });
    for (const path of [
      "farts/a-public", "farts/a-public/private/location", "farts/a-public/reactions/bob",
      "farts/a-private", "farts/a-private/private/location",
      "farts/a-removed", "farts/a-removed/private/location",
      "farts/b-public/reactions/alice",
      "blocks/alice_bob", "blocks/bob_alice",
      "follow_relationships/alice_bob", "follow_relationships/bob_alice", "follow_relationships/carol_alice",
      "follow_declines/carol_alice",
      "moderation_reports/alice_FART_b-hidden",
      "user_entitlements/alice", "rewarded_unlocks/alice/tokens/t1",
      "users/alice", "users/alice/private/account", "users/alice/private/log_guard", "users/alice/devices/d1",
      "users/alice/private/notification_prefs",
      "user_stats/alice", "public_stats/alice", "follow_gates/alice",
    ]) {
      expect(await exists(path), path).toBe(false);
    }
  });

  it("leaves everyone else's data alone, including report counts and hidden flags", async () => {
    await deleteUserData(db, "alice");

    for (const path of [
      "farts/b-public", "farts/b-public/private/location", "farts/b-public/reactions/carol",
      "farts/b-hidden", "farts/b-hidden/private/location",
      "blocks/bob_carol", "follow_relationships/bob_carol",
      "moderation_reports/carol_FART_a-public",
      "user_entitlements/bob", "rewarded_unlocks/bob/tokens/t1",
      "users/bob", "users/bob/private/account", "users/bob/private/log_guard", "users/bob/devices/d1",
      "users/bob/private/notification_prefs",
      "user_stats/bob", "public_stats/bob", "follow_gates/bob",
    ]) {
      expect(await exists(path), path).toBe(true);
    }
    const bPublic = (await db.doc("farts/b-public").get()).data();
    expect(bPublic?.report_count).toBe(2);
    expect(bPublic?.is_hidden).toBe(false);
    const bHidden = (await db.doc("farts/b-hidden").get()).data();
    expect(bHidden?.report_count).toBe(3);
    expect(bHidden?.is_hidden).toBe(true);
  });

  it("is idempotent: a second run finds nothing and changes nothing", async () => {
    await deleteUserData(db, "alice");

    expect(await deleteUserData(db, "alice"))
      .toEqual({ farts: 0, reactions: 0, blocks: 0, follows: 0, reports: 0, monetization: 0, profile: 0 });
    expect(await exists("users/bob")).toBe(true);
    expect(await exists("farts/b-public/reactions/carol")).toBe(true);
  });
});

describe("deleteAccount handler with the real data pass", () => {
  it("deletes alice, her Auth user once, and leaves a sweep marker about two hours out", async () => {
    const authDeletes: string[] = [];
    const before = Date.now();

    const result = await handleDeleteAccount(
      {
        deleteData: (uid) => deleteUserData(db, uid),
        deleteAuthUser: async (uid) => {
          authDeletes.push(uid);
        },
        scheduleSweep: (uid) => scheduleSweep(db, uid),
      },
      { uid: "alice" },
    );

    expect(result).toEqual({ status: "deleted" });
    expect(authDeletes).toEqual(["alice"]);
    expect(await exists("users/alice")).toBe(false);
    const marker = (await db.doc("account_deletions/alice").get()).data();
    expect(Object.keys(marker ?? {})).toEqual(["expire_at"]);
    const expireAt = (marker?.expire_at as Timestamp).toMillis();
    expect(expireAt).toBeGreaterThanOrEqual(before + SWEEP_DELAY_MS);
    expect(expireAt).toBeLessThanOrEqual(Date.now() + SWEEP_DELAY_MS);
  });
});

describe("onAccountDeletionExpired handler", () => {
  it("sweeps data written after the first pass, once per event", async () => {
    await deleteUserData(db, "alice");
    // A second device with a still-valid token re-created a profile and logged a fart.
    await db.doc("users/alice").set({ user_id: "alice", display_name: "Zombie" });
    await db.doc("farts/a-late").set(fart("a-late", "alice"));
    await db.doc("farts/a-late/private/location").set(location);

    expect(await handleAccountDeletionExpired(db, "event-1", "alice")).toBe("ran");

    expect(await exists("users/alice")).toBe(false);
    expect(await exists("farts/a-late")).toBe(false);
    expect(await exists("farts/a-late/private/location")).toBe(false);
    expect(await exists("users/bob")).toBe(true);

    await db.doc("users/alice").set({ user_id: "alice", display_name: "Again" });
    expect(await handleAccountDeletionExpired(db, "event-1", "alice")).toBe("skipped");
    expect(await exists("users/alice")).toBe(true);
  });
});
