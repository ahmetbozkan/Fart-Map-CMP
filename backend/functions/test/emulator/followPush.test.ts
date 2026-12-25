import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, Timestamp, type Firestore } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { afterAll, beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import type { FollowMessage, PushSender, PushSendResult } from "../../src/lib/push";
import { PUSH_TTL_MS, PUSH_WINDOW_MS } from "../../src/lib/push";
import {
  buildFollowMessage,
  classifyFollowPush,
  followCopy,
  handleFollowPush,
  pushName,
} from "../../src/triggers/followPush";

// Admin SDK against the Firestore emulator (FIRESTORE_EMULATOR_HOST is set by `firebase emulators:exec`).
let app: App;
let db: Firestore;

beforeAll(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
  app = initializeApp({ projectId: "demo-fartmap" }, "follow-push-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});

let logCalls: unknown[][];
beforeEach(async () => {
  for (const name of ["function_runs", "users", "blocks", "follow_relationships", "follow_declines", "follow_push_windows"]) {
    await db.recursiveDelete(db.collection(name));
  }
  vi.restoreAllMocks();
  logCalls = [];
  for (const level of ["info", "warn", "error"] as const) {
    vi.spyOn(logger, level).mockImplementation((...args: unknown[]) => {
      logCalls.push([level, ...args]);
    });
  }
  for (const uid of ["alice", "bob", "carol", "teen", "teen2"]) {
    await db.doc(`users/${uid}`).set({ user_id: uid, display_name: `Gassy ${uid}` });
    await db.doc(`users/${uid}/private/account`).set({ age_band: uid.startsWith("teen") ? "AGE_13_17" : "AGE_18_PLUS" });
  }
  await db.doc("users/alice/devices/d1").set({ fcm_token: "token-alice", platform: "IOS", updated_at: Timestamp.fromMillis(NOW) });
  await db.doc("users/teen/devices/d1").set({ fcm_token: "token-teen", platform: "ANDROID", updated_at: Timestamp.fromMillis(NOW) });
  await db.doc("users/teen2/devices/d1").set({ fcm_token: "token-teen2", platform: "ANDROID", updated_at: Timestamp.fromMillis(NOW) });
});

const NOW = 1_800_000_000_000;
const DAY = 24 * 60 * 60 * 1000;
const edge = (from: string, to: string, status: string) => ({ from_user_id: from, to_user_id: to, status });

function fakeSender(results?: PushSendResult[]): { send: PushSender<FollowMessage>; messages: FollowMessage[] } {
  const messages: FollowMessage[] = [];
  return {
    messages,
    send: async (message) => {
      messages.push(message);
      return results ?? message.tokens.map(() => ({ success: true }));
    },
  };
}

/** Writes the edge as it now stands and runs the handler for the write. */
async function write(
  sender: ReturnType<typeof fakeSender>,
  before: ReturnType<typeof edge> | undefined,
  after: ReturnType<typeof edge>,
  eventTimeMs = NOW,
  nowMs = NOW,
) {
  await db.doc(`follow_relationships/${after.from_user_id}_${after.to_user_id}`).set(after);
  return handleFollowPush(db, sender.send, before, after, eventTimeMs, nowMs);
}

describe("classifyFollowPush", () => {
  it("maps the three writes and nothing else", () => {
    expect(classifyFollowPush(undefined, edge("bob", "alice", "APPROVED")))
      .toEqual({ type: "new_follower", recipient: "alice", actor: "bob", status: "APPROVED" });
    expect(classifyFollowPush(undefined, edge("teen", "teen2", "PENDING")))
      .toEqual({ type: "follow_request", recipient: "teen2", actor: "teen", status: "PENDING" });
    expect(classifyFollowPush(edge("teen", "teen2", "PENDING"), edge("teen", "teen2", "APPROVED")))
      .toEqual({ type: "follow_accepted", recipient: "teen", actor: "teen2", status: "APPROVED" });
    expect(classifyFollowPush(edge("bob", "alice", "APPROVED"), undefined)).toBeNull();
    expect(classifyFollowPush(edge("teen", "teen2", "PENDING"), undefined)).toBeNull();
  });
});

describe("pushName and copy", () => {
  it("cleans and shortens names, falls back to Someone", () => {
    expect(pushName("  Gassy Bob ")).toBe("Gassy Bob");
    expect(pushName("Bob\u202Eevil")).toBe("Bobevil");
    expect(pushName("A".repeat(40))).toBe(`${"A".repeat(23)}…`);
    expect(pushName("")).toBe("Someone");
    expect(pushName(undefined)).toBe("Someone");
  });

  it("words the batched update by count", () => {
    expect(followCopy("new_follower", "Bob", 1).body).toContain("Bob and 1 other are");
    expect(followCopy("new_follower", "Bob", 3).body).toContain("Bob and 3 others are");
  });

  it("links to the actor's profile, or to Followers for a request; no uid in the tag", () => {
    const accepted = buildFollowMessage({ type: "follow_accepted", recipient: "teen", actor: "teen2", status: "APPROVED" }, "T", ["t"], NOW);
    expect(accepted.data).toEqual({ notification_type: "follow_accepted", link: "fartmap://user/teen2" });
    expect(accepted.android.notification.tag).not.toContain("teen2");
    const request = buildFollowMessage({ type: "follow_request", recipient: "teen2", actor: "teen", status: "PENDING" }, "T", ["t"], NOW);
    expect(request.data.link).toBe("fartmap://followers");
  });
});

describe("handleFollowPush", () => {
  it("sends the new-follower push with the follower's name", async () => {
    const sender = fakeSender();
    expect(await write(sender, undefined, edge("bob", "alice", "APPROVED"))).toBe("sent");
    expect(sender.messages[0].tokens).toEqual(["token-alice"]);
    expect(sender.messages[0].notification.body).toContain("Gassy bob is now following you");
    expect(sender.messages[0].android.notification.channelId).toBe("follows");
  });

  it("batches a second follower within the hour as a quiet update", async () => {
    const sender = fakeSender();
    await write(sender, undefined, edge("bob", "alice", "APPROVED"));
    expect(await write(sender, undefined, edge("carol", "alice", "APPROVED"), NOW + 1000, NOW + 1000)).toBe("updated");
    expect(sender.messages[1].notification.body).toContain("Gassy carol and 1 other");
    expect(sender.messages[1].android.notification.channelId).toBe("follows_quiet");
    expect(sender.messages[1].apns.payload.aps).toEqual({ "interruption-level": "passive" });
    // After the window (and the day) a new follow buzzes again.
    const later = NOW + PUSH_WINDOW_MS + DAY;
    expect(await write(sender, undefined, edge("carol", "alice", "APPROVED"), later, later)).toBe("sent");
  });

  it("keeps a teen follower anonymous to an adult: no name, no profile link (decision 14)", async () => {
    const sender = fakeSender();
    expect(await write(sender, undefined, edge("teen", "alice", "APPROVED"))).toBe("sent");
    expect(sender.messages[0].notification.body).toBe("Someone new is following you. Keep it smelly.");
    expect(sender.messages[0].data.link).toBe("fartmap://followers");
    expect(JSON.stringify(sender.messages[0])).not.toContain("teen");
    // Batched with a named adult follower after it, the update names the adult only.
    expect(await write(sender, undefined, edge("bob", "alice", "APPROVED"), NOW + 1000, NOW + 1000)).toBe("updated");
    expect(sender.messages[1].notification.body).toContain("Gassy bob and 1 other");
  });

  it("an anonymous newest follower makes the update count people", async () => {
    const sender = fakeSender();
    await write(sender, undefined, edge("bob", "alice", "APPROVED"));
    await write(sender, undefined, edge("teen", "alice", "APPROVED"), NOW + 1000, NOW + 1000);
    expect(sender.messages[1].notification.body).toBe("2 new people are following you. Fame smells good.");
  });

  it("fails closed to anonymous when the follower's age band is missing", async () => {
    await db.doc("users/carol/private/account").delete();
    const sender = fakeSender();
    await write(sender, undefined, edge("carol", "alice", "APPROVED"));
    expect(sender.messages[0].notification.body).toBe("Someone new is following you. Keep it smelly.");
  });

  it("pushes one follower at most once a day, even after an unfollow and a refollow", async () => {
    const sender = fakeSender();
    expect(await write(sender, undefined, edge("bob", "alice", "APPROVED"))).toBe("sent");
    expect(await write(sender, undefined, edge("bob", "alice", "APPROVED"), NOW + 60_000, NOW + 60_000)).toBe("skipped_duplicate");
    expect(sender.messages).toHaveLength(1);
  });

  it("sends the teen request and the acceptance", async () => {
    const sender = fakeSender();
    expect(await write(sender, undefined, edge("teen", "teen2", "PENDING"))).toBe("sent");
    expect(sender.messages[0].tokens).toEqual(["token-teen2"]);
    expect(sender.messages[0].notification.body).toBe("Gassy teen wants to follow you.");
    expect(await write(sender, edge("teen", "teen2", "PENDING"), edge("teen", "teen2", "APPROVED"))).toBe("sent");
    expect(sender.messages[1].tokens).toEqual(["token-teen"]);
    expect(sender.messages[1].notification.body).toBe("Gassy teen2 accepted your follow request.");
  });

  it("stays silent for a request the target already declined", async () => {
    const sender = fakeSender();
    await db.doc("follow_declines/teen_teen2").set({ from_user_id: "teen", to_user_id: "teen2", declined_at: Timestamp.fromMillis(NOW) });
    expect(await write(sender, undefined, edge("teen", "teen2", "PENDING"))).toBe("skipped_declined");
    expect(sender.messages).toHaveLength(0);
  });

  it("skips an edge that is gone, a block, a stale event, no devices and unfollows", async () => {
    const sender = fakeSender();
    const gone = edge("bob", "alice", "APPROVED");
    expect(await handleFollowPush(db, sender.send, undefined, gone, NOW, NOW)).toBe("skipped_gone");
    await db.doc("blocks/alice_carol").set({ blocker_id: "alice", blocked_id: "carol" });
    expect(await write(sender, undefined, edge("carol", "alice", "APPROVED"))).toBe("skipped_blocked");
    expect(await write(sender, undefined, edge("teen", "alice", "APPROVED"), NOW - PUSH_TTL_MS - 1, NOW)).toBe("skipped_stale");
    expect(await write(sender, undefined, edge("alice", "bob", "APPROVED"))).toBe("skipped_no_devices");
    expect(await handleFollowPush(db, sender.send, edge("bob", "alice", "APPROVED"), undefined, NOW, NOW)).toBe("skipped_none");
    expect(sender.messages).toHaveLength(0);
  });

  it("a failed buzz frees the alert, so the next follower buzzes instead of updating quietly", async () => {
    const failing: PushSender<FollowMessage> = async () => {
      throw Object.assign(new Error("boom"), { code: "messaging/internal-error" });
    };
    await expect(write({ send: failing, messages: [] }, undefined, edge("bob", "alice", "APPROVED"))).rejects.toThrow();
    const sender = fakeSender();
    expect(await write(sender, undefined, edge("carol", "alice", "APPROVED"), NOW + 1000, NOW + 1000)).toBe("sent");
    expect(sender.messages[0].android.notification.channelId).toBe("follows");
  });

  it("a failed send throws for a retry, which buzzes again", async () => {
    const failing: PushSender<FollowMessage> = async () => {
      throw Object.assign(new Error("boom token-alice"), { code: "messaging/internal-error" });
    };
    await expect(write({ send: failing, messages: [] }, undefined, edge("bob", "alice", "APPROVED"))).rejects.toThrow("follow_push_send_failed");
    const sender = fakeSender();
    expect(await handleFollowPush(db, sender.send, undefined, edge("bob", "alice", "APPROVED"), NOW, NOW + 5000)).toBe("sent");
    expect(JSON.stringify(logCalls)).not.toContain("token-alice");
  });

  it("logs no uid or name", async () => {
    await write(fakeSender(), undefined, edge("bob", "alice", "APPROVED"));
    const text = JSON.stringify(logCalls);
    expect(text).not.toContain("bob");
    expect(text).not.toContain("Gassy");
  });
});

describe("onFollowPush: the recipient's choice (settings-safety decision 1)", () => {
  const prefs = (uid: string, data: Record<string, unknown>) => db.doc(`users/${uid}/private/notification_prefs`).set(data);

  it("one switch covers new followers, requests and acceptances", async () => {
    await prefs("alice", { follows: false });
    await prefs("teen", { follows: false });
    const sender = fakeSender();
    expect(await write(sender, undefined, edge("bob", "alice", "APPROVED"))).toBe("skipped_switched_off");
    expect(await write(sender, undefined, edge("teen2", "teen", "PENDING"))).toBe("skipped_switched_off");
    expect(await write(sender, edge("teen", "teen2", "PENDING"), edge("teen", "teen2", "APPROVED"))).toBe("skipped_switched_off");
    expect(sender.messages).toHaveLength(0);
    expect((await db.collection("follow_push_windows").get()).size).toBe(0);
  });

  it("a follower gained while it was off isn't counted later", async () => {
    await prefs("alice", { follows: false });
    const sender = fakeSender();
    await write(sender, undefined, edge("bob", "alice", "APPROVED"));
    await prefs("alice", { follows: true });
    expect(await write(sender, undefined, edge("carol", "alice", "APPROVED"))).toBe("sent");
    expect(sender.messages[0].notification.title).toBe("New follower 👀");
  });

  it("the reactions switch and the follower's own choice don't matter", async () => {
    await prefs("alice", { reactions: false });
    await prefs("bob", { follows: false });
    expect(await write(fakeSender(), undefined, edge("bob", "alice", "APPROVED"))).toBe("sent");
  });
});
