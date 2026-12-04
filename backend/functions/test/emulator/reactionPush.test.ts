import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { DocumentReference, getFirestore, Timestamp, type Firestore } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { afterAll, beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import type { PushSender, PushSendResult, ReactionMessage } from "../../src/lib/push";
import { handleReactionCreated, REACTION_COPY } from "../../src/triggers/reactionPush";

// Admin SDK against the Firestore emulator (FIRESTORE_EMULATOR_HOST is set by `firebase emulators:exec`).
let app: App;
let db: Firestore;

beforeAll(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
  app = initializeApp({ projectId: "demo-fartmap" }, "reaction-push-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});

let logCalls: unknown[][];
beforeEach(async () => {
  for (const collection of ["function_runs", "farts", "users", "blocks"]) {
    await db.recursiveDelete(db.collection(collection));
  }
  vi.restoreAllMocks();
  logCalls = [];
  for (const level of ["info", "warn", "error"] as const) {
    vi.spyOn(logger, level).mockImplementation((...args: unknown[]) => {
      logCalls.push([level, ...args]);
    });
  }
});

const NOW = 1_800_000_000_000;
const NOT_REGISTERED = "messaging/registration-token-not-registered";
const TOKEN_A = "token-phone-0123456789";
const TOKEN_B = "token-tablet-0123456789";

async function seedFart(fartId: string, overrides: Record<string, unknown> = {}) {
  await db.doc(`farts/${fartId}`).set({
    author_user_id: "alice",
    visibility_mode: "PUBLIC",
    description_text: "secret caption",
    public_lat: 41.01,
    public_lng: 28.97,
    coarse_location_key: "sxk9w2",
    is_hidden: false,
    is_removed: false,
    ...overrides,
  });
}

async function seedDevice(uid: string, deviceId: string, token: string, updatedAtMs: number) {
  await db.doc(`users/${uid}/devices/${deviceId}`).set({
    fcm_token: token,
    platform: "ANDROID",
    updated_at: Timestamp.fromMillis(updatedAtMs),
  });
}

interface FakeSender { send: PushSender; messages: ReactionMessage[] }

/** Records each message; returns [results] (default: all success) after the optional [onSend] hook. */
function fakeSender(results?: PushSendResult[], onSend?: () => Promise<void>): FakeSender {
  const messages: ReactionMessage[] = [];
  return {
    messages,
    send: async (message) => {
      messages.push(message);
      if (onSend) await onSend();
      return results ?? message.tokens.map(() => ({ success: true }));
    },
  };
}

const react = (sender: FakeSender, fartId = "f1", reactor = "bob", type: unknown = "DEAD", eventTimeMs = NOW) =>
  handleReactionCreated(db, sender.send, fartId, reactor, { type }, eventTimeMs, NOW);

const exists = async (path: string) => (await db.doc(path).get()).exists;
const logged = (event: string) => logCalls.find((call) => call[1] === event);

async function seedAliceWithTwoDevices() {
  await seedFart("f1");
  await seedDevice("alice", "d1", TOKEN_A, NOW - 2000);
  await seedDevice("alice", "d2", TOKEN_B, NOW - 1000);
}

describe("onReactionCreated: push the author (STORY-01-08-03)", () => {
  it("sends one DEAD push to both of alice's devices and logs reaction_received", async () => {
    await seedAliceWithTwoDevices();
    const sender = fakeSender();
    expect(await react(sender)).toBe("sent");

    expect(sender.messages).toHaveLength(1);
    const message = sender.messages[0];
    expect([...message.tokens].sort()).toEqual([TOKEN_A, TOKEN_B].sort());
    expect(message.notification).toEqual(REACTION_COPY.DEAD);
    expect(message.data).toEqual({ notification_type: "reaction", fart_id: "f1", link: "fartmap://fart/f1" });
    expect(message.android).toEqual({ collapseKey: "f1", ttl: 86_400_000, notification: { channelId: "reactions", tag: "f1" } });
    expect(message.apns.headers["apns-collapse-id"]).toBe("f1");
    expect(message.apns.headers["apns-expiration"]).toBe(String(NOW / 1000 + 86_400));
    expect(message.apns.payload.aps.sound).toBe("default");

    expect(logged("reaction_received")?.[2]).toEqual({ type: "DEAD", devices: 2, delivered: 2 });
  });

  it("carries no uid, caption or location in the message", async () => {
    await seedAliceWithTwoDevices();
    const sender = fakeSender();
    await react(sender);
    const serialized = JSON.stringify(sender.messages[0]);
    for (const forbidden of ["alice", "bob", "description", "secret caption", "41.0", "28.9", "sxk9w2"]) {
      expect(serialized).not.toContain(forbidden);
    }
  });

  it("skips self, missing, removed, hidden, blocked either way, unknown type and no devices", async () => {
    await seedDevice("alice", "d1", TOKEN_A, NOW);
    const sender = fakeSender();

    await seedFart("self");
    expect(await react(sender, "self", "alice")).toBe("skipped_self");
    expect(await react(sender, "gone")).toBe("skipped_missing");
    await seedFart("removed", { is_removed: true });
    expect(await react(sender, "removed")).toBe("skipped_removed");
    await seedFart("hidden", { is_hidden: true });
    expect(await react(sender, "hidden")).toBe("skipped_hidden");

    await seedFart("blocked1");
    await db.doc("blocks/alice_bob").set({ blocker_user_id: "alice", blocked_user_id: "bob" });
    expect(await react(sender, "blocked1")).toBe("skipped_blocked");
    await db.doc("blocks/alice_bob").delete();
    await seedFart("blocked2");
    await db.doc("blocks/bob_alice").set({ blocker_user_id: "bob", blocked_user_id: "alice" });
    expect(await react(sender, "blocked2")).toBe("skipped_blocked");
    await db.doc("blocks/bob_alice").delete();

    await seedFart("typed");
    expect(await react(sender, "typed", "bob", "LOVE")).toBe("skipped_type");

    await seedFart("nodevices", { author_user_id: "dave" });
    expect(await react(sender, "nodevices")).toBe("skipped_no_devices");

    expect(sender.messages).toHaveLength(0);
    expect(logCalls.filter((call) => call[1] === "onReactionCreated_done")).toHaveLength(8);
  });

  it("pushes once per reactor per fart; another reactor pushes again", async () => {
    await seedAliceWithTwoDevices();
    const sender = fakeSender();
    expect(await react(sender)).toBe("sent");
    expect(await react(sender)).toBe("skipped_duplicate"); // redelivery
    expect(await react(sender, "f1", "bob", "TOXIC")).toBe("skipped_duplicate"); // unreact + react again
    expect(sender.messages).toHaveLength(1);
    expect(await react(sender, "f1", "carol")).toBe("sent");
    expect(sender.messages).toHaveLength(2);
  });

  it("rethrows a send failure and releases the claim; the next delivery sends", async () => {
    await seedAliceWithTwoDevices();
    const failing: PushSender = async () => {
      throw Object.assign(new Error(`fcm down for ${TOKEN_A}`), { code: "messaging/internal-error" });
    };
    const rejection = handleReactionCreated(db, failing, "f1", "bob", { type: "DEAD" }, NOW, NOW);
    await expect(rejection).rejects.toThrow("push_send_failed: messaging/internal-error");
    await expect(rejection).rejects.not.toThrow(TOKEN_A); // sanitized: the SDK message never escapes
    expect(logged("push_send_failed")?.[2]).toEqual({ code: "messaging/internal-error" });
    const sender = fakeSender();
    expect(await react(sender)).toBe("sent");
    expect(sender.messages).toHaveLength(1);
  });

  it("drops a delivery older than a day and marks it done", async () => {
    await seedAliceWithTwoDevices();
    const sender = fakeSender();
    expect(await react(sender, "f1", "bob", "DEAD", NOW - 86_400_001)).toBe("skipped_stale");
    expect(await react(sender)).toBe("skipped_duplicate");
    expect(sender.messages).toHaveLength(0);
  });

  it("targets the newest 10 of 12 devices", async () => {
    await seedFart("f1");
    for (let i = 0; i < 12; i++) await seedDevice("alice", `d${i}`, `token-${i}`, NOW - 100_000 + i * 1000);
    const sender = fakeSender();
    expect(await react(sender)).toBe("sent");
    const expected = Array.from({ length: 10 }, (_, i) => `token-${i + 2}`);
    expect([...sender.messages[0].tokens].sort()).toEqual(expected.sort());
  });
});

describe("onReactionCreated: stale token cleanup (STORY-01-08-03)", () => {
  /** Devices in send order (newest first): d2 (TOKEN_B), then d1 (TOKEN_A). */
  it("deletes a not-registered token's doc and keeps one with another error", async () => {
    await seedAliceWithTwoDevices();
    const sender = fakeSender([
      { success: false, errorCode: NOT_REGISTERED },
      { success: false, errorCode: "messaging/invalid-argument" },
    ]);
    expect(await react(sender)).toBe("sent");
    expect(await exists("users/alice/devices/d2")).toBe(false);
    expect(await exists("users/alice/devices/d1")).toBe(true);
    expect(logged("push_stale_tokens_removed")?.[2]).toEqual({ count: 1 });
    expect(logged("reaction_push_undelivered")?.[2]).toEqual({
      devices: 2,
      codes: [NOT_REGISTERED, "messaging/invalid-argument"],
    });
  });

  it("logs the error code of a partial failure", async () => {
    await seedAliceWithTwoDevices();
    await react(fakeSender([{ success: true }, { success: false, errorCode: "messaging/internal-error" }]));
    expect(logged("reaction_push_partial")?.[2]).toEqual({ failed: 1, codes: ["messaging/internal-error"] });
  });

  it("keeps a doc rewritten with a new token during the send", async () => {
    await seedAliceWithTwoDevices();
    const sender = fakeSender(
      [{ success: false, errorCode: NOT_REGISTERED }, { success: true }],
      () => seedDevice("alice", "d2", "token-fresh-0123456789", NOW),
    );
    expect(await react(sender)).toBe("sent");
    expect((await db.doc("users/alice/devices/d2").get()).get("fcm_token")).toBe("token-fresh-0123456789");
    expect(logged("push_stale_token_kept")).toBeDefined();
  });

  it("does not throw when the doc is already gone", async () => {
    await seedAliceWithTwoDevices();
    const sender = fakeSender(
      [{ success: false, errorCode: NOT_REGISTERED }, { success: true }],
      async () => {
        await db.doc("users/alice/devices/d2").delete();
      },
    );
    expect(await react(sender)).toBe("sent");
  });

  it("deletes nothing when the result count differs from the token count", async () => {
    await seedAliceWithTwoDevices();
    const sender = fakeSender([{ success: false, errorCode: NOT_REGISTERED }]);
    expect(await react(sender)).toBe("sent");
    expect(await exists("users/alice/devices/d1")).toBe(true);
    expect(await exists("users/alice/devices/d2")).toBe(true);
    expect(logged("push_result_mismatch")?.[2]).toEqual({ devices: 2, results: 1 });
  });

  it("never re-sends after a cleanup failure", async () => {
    await seedAliceWithTwoDevices();
    vi.spyOn(DocumentReference.prototype, "delete").mockRejectedValue(Object.assign(new Error("internal"), { code: 13 }));
    const sender = fakeSender([{ success: false, errorCode: NOT_REGISTERED }, { success: true }]);
    expect(await react(sender)).toBe("sent");
    expect(logged("push_stale_delete_failed")?.[2]).toEqual({ count: 1, code: 13 });
    expect(await react(sender)).toBe("skipped_duplicate");
    expect(sender.messages).toHaveLength(1);
  });

  it("never logs a token, a uid or coordinates", async () => {
    await seedAliceWithTwoDevices();
    await react(fakeSender([{ success: false, errorCode: NOT_REGISTERED }, { success: true }]));
    await react(fakeSender([{ success: true }]), "f1", "carol");
    await react(fakeSender(), "f1", "erin", "LOVE");
    const all = JSON.stringify(logCalls);
    for (const forbidden of [TOKEN_A, TOKEN_B, "alice", "bob", "carol", "erin", "41.0", "28.9", "sxk9w2"]) {
      expect(all).not.toContain(forbidden);
    }
  });
});
