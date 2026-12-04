import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { DocumentReference, getFirestore, Timestamp, type Firestore } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { afterAll, beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import { handleDeviceWritten } from "../../src/triggers/deviceWritten";

// Admin SDK against the Firestore emulator (FIRESTORE_EMULATOR_HOST is set by `firebase emulators:exec`).
let app: App;
let db: Firestore;

beforeAll(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
  app = initializeApp({ projectId: "demo-fartmap" }, "device-written-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});

let logCalls: unknown[][];
beforeEach(async () => {
  for (const collection of ["function_runs", "users", "farts"]) {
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

const T = "shared-token-0123456789-abcdef";
let eventCounter = 0;

async function seedDevice(uid: string, deviceId: string, token: string, updatedAtMs: number) {
  await db.doc(`users/${uid}/devices/${deviceId}`).set({
    fcm_token: token,
    platform: "ANDROID",
    updated_at: Timestamp.fromMillis(updatedAtMs),
  });
}

/** Runs the handler for a write of [uid]/[deviceId] with a fresh event id (or [eventId]). */
const written = (uid: string, deviceId: string, eventId = `evt-${++eventCounter}`) =>
  handleDeviceWritten(db, eventId, uid, deviceId, { fcm_token: "event-data-is-ignored" });

const exists = async (path: string) => (await db.doc(path).get()).exists;
const logged = (event: string) => logCalls.find((call) => call[1] === event);

describe("onDeviceWritten: one doc per token (STORY-01-08-03)", () => {
  it("deletes the older doc under another uid when the newer one is written", async () => {
    await seedDevice("alice", "a1", T, 1000);
    await seedDevice("bob", "b1", T, 2000);
    expect(await written("bob", "b1")).toBe("cleaned");
    expect(await exists("users/alice/devices/a1")).toBe(false);
    expect(await exists("users/bob/devices/b1")).toBe(true);
    expect(logged("push_token_duplicates_removed")?.[2]).toEqual({ count: 1 });
  });

  it("lets a rewritten leftover with the same token delete the other uid's doc", async () => {
    await seedDevice("alice", "a1", T, 1000);
    await seedDevice("bob", "b1", T, 2000);
    await seedDevice("alice", "a1", T, 3000); // same-token update, now the newest
    expect(await written("alice", "a1")).toBe("cleaned");
    expect(await exists("users/bob/devices/b1")).toBe(false);
    expect(await exists("users/alice/devices/a1")).toBe(true);

    expect(await written("bob", "b1")).toBe("skipped_missing"); // b1's late trigger
    expect(await written("alice", "a1")).toBe("noop");
  });

  it("deletes the written doc itself when it is the older one", async () => {
    await seedDevice("alice", "a1", T, 1000);
    await seedDevice("bob", "b1", T, 2000);
    expect(await written("alice", "a1")).toBe("cleaned");
    expect(await exists("users/alice/devices/a1")).toBe(false);
    expect(await exists("users/bob/devices/b1")).toBe(true);
  });

  it.each([["alice", "a1"], ["bob", "b1"]])("keeps the lexically greater path on a tie (handler for %s)", async (uid, id) => {
    await seedDevice("alice", "a1", T, 1000);
    await seedDevice("bob", "b1", T, 1000);
    await written(uid, id);
    expect(await exists("users/alice/devices/a1")).toBe(false);
    expect(await exists("users/bob/devices/b1")).toBe(true);
  });

  it("cleans a same-uid duplicate and leaves other tokens alone", async () => {
    await seedDevice("alice", "old", T, 1000);
    await seedDevice("alice", "new", T, 2000);
    await seedDevice("alice", "other", "another-token-0123456789", 500);
    expect(await written("alice", "new")).toBe("cleaned");
    expect(await exists("users/alice/devices/old")).toBe(false);
    expect(await exists("users/alice/devices/new")).toBe(true);
    expect(await exists("users/alice/devices/other")).toBe(true);
  });

  it("does nothing on a delete event", async () => {
    await seedDevice("alice", "a1", T, 1000);
    await seedDevice("bob", "b1", T, 2000);
    expect(await handleDeviceWritten(db, "evt-delete", "alice", "zz", undefined)).toBe("skipped_deleted");
    expect(await exists("users/alice/devices/a1")).toBe(true);
    expect(await exists("users/bob/devices/b1")).toBe(true);
    expect((await db.collection("function_runs").get()).size).toBe(0);
  });

  it("skips a doc that is already gone", async () => {
    expect(await written("alice", "missing")).toBe("skipped_missing");
  });
});

describe("onDeviceWritten: delete guards (STORY-01-08-03)", () => {
  it("leaves a same-token doc outside users/{uid}/devices alone", async () => {
    await db.doc("farts/x/devices/y").set({ fcm_token: T, updated_at: Timestamp.fromMillis(500) });
    await seedDevice("alice", "a1", T, 1000);
    expect(await written("alice", "a1")).toBe("noop");
    expect(await exists("farts/x/devices/y")).toBe(true);
  });

  it("deletes at most 20 duplicates per event", async () => {
    for (let i = 0; i < 23; i++) await seedDevice(`user${i}`, "d", T, 1000 + i);
    await written("user0", "d");
    expect(logged("push_token_duplicates_removed")?.[2]).toEqual({ count: 20 });
    let left = 0;
    for (let i = 0; i < 23; i++) if (await exists(`users/user${i}/devices/d`)) left++;
    expect(left).toBe(3);
  });

  it("keeps a duplicate that changed before its delete", async () => {
    await seedDevice("alice", "a1", T, 1000);
    await seedDevice("bob", "b1", T, 2000);
    const original = DocumentReference.prototype.delete;
    vi.spyOn(DocumentReference.prototype, "delete").mockImplementation(async function (
      this: DocumentReference,
      ...args: Parameters<DocumentReference["delete"]>
    ) {
      if (this.path === "users/alice/devices/a1") await seedDevice("alice", "a1", "rotated-token-0123456789", 3000);
      return original.apply(this, args);
    });
    expect(await written("bob", "b1")).toBe("noop");
    expect(await exists("users/alice/devices/a1")).toBe(true);
    expect(logged("push_duplicate_kept")).toBeDefined();
  });

  it("rethrows a delete failure as its code only and releases the claim", async () => {
    await seedDevice("alice", "a1", T, 1000);
    await seedDevice("bob", "b1", T, 2000);
    const original = DocumentReference.prototype.delete;
    const spy = vi.spyOn(DocumentReference.prototype, "delete").mockImplementation(async function (
      this: DocumentReference,
      ...args: Parameters<DocumentReference["delete"]>
    ) {
      if (this.path === "users/alice/devices/a1") throw Object.assign(new Error(`internal ${this.path}`), { code: 13 });
      return original.apply(this, args);
    });
    await expect(written("bob", "b1", "evt-fail")).rejects.toThrow(/^push_device_cleanup_failed: 13$/);
    expect(logged("push_device_cleanup_failed")?.[2]).toEqual({ code: 13 });
    spy.mockRestore();
    expect(await written("bob", "b1", "evt-fail")).toBe("cleaned");
  });

  it("does not trim when the written doc lost the election", async () => {
    for (let i = 0; i < 11; i++) await seedDevice("alice", `d${i}`, `token-${i}-0123456789`, 1000 + i);
    await seedDevice("alice", "a1", T, 500);
    await seedDevice("bob", "b1", T, 2000);
    expect(await written("alice", "a1")).toBe("cleaned");
    expect((await db.collection("users/alice/devices").get()).size).toBe(11);
    expect(logged("push_devices_trimmed")).toBeUndefined();
  });
});

describe("onDeviceWritten: per-user cap (STORY-01-08-03)", () => {
  it("keeps the newest 10 of 12 devices", async () => {
    for (let i = 0; i < 12; i++) await seedDevice("alice", `d${i}`, `token-${i}-0123456789`, 1000 + i);
    expect(await written("alice", "d11")).toBe("cleaned");
    const left = (await db.collection("users/alice/devices").get()).docs.map((doc) => doc.id).sort();
    expect(left).toEqual(Array.from({ length: 10 }, (_, i) => `d${i + 2}`).sort());
    expect(logged("push_devices_trimmed")?.[2]).toEqual({ count: 2 });
  });
});

describe("onDeviceWritten: idempotency and logs (STORY-01-08-03)", () => {
  it("runs once per event", async () => {
    await seedDevice("alice", "a1", T, 1000);
    expect(await written("alice", "a1", "evt-same")).toBe("noop");
    expect(await written("alice", "a1", "evt-same")).toBe("skipped_duplicate");
  });

  it("never logs a token, a uid or a device id", async () => {
    await seedDevice("alice", "device-alice-1", T, 1000);
    await seedDevice("bob", "device-bob-1", T, 2000);
    await written("bob", "device-bob-1");
    await written("alice", "device-alice-1");
    const all = JSON.stringify(logCalls);
    for (const forbidden of [T, "alice", "bob", "device-alice-1", "device-bob-1"]) {
      expect(all).not.toContain(forbidden);
    }
  });
});
