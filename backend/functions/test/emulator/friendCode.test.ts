import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, Timestamp, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import {
  DAY_MS, HOUR_MS, handleGetFriendCode, handleLookUpFriendCode, handleResetFriendCode,
} from "../../src/callables/friendCode";
import { deleteUserData } from "../../src/callables/deleteAccount";
import { parseFriendCode } from "../../src/lib/friendCode";

const logged = vi.hoisted(() => [] as unknown[][]);
vi.mock("firebase-functions", () => ({
  logger: { info: (...args: unknown[]) => logged.push(args), error: (...args: unknown[]) => logged.push(args) },
}));

// Admin SDK against the Firestore emulator (FIRESTORE_EMULATOR_HOST is set by `firebase emulators:exec`).
let app: App;
let db: Firestore;

const T0 = 1_800_000_000_000;
const CODE: Record<string, string> = {
  alice: "LOUD-TACO-7K4Q", bob: "BOLD-YETI-X2H7", teen: "TINY-GONG-9WD3", teen2: "ICY-SOFA-4TR9", nobody: "WILD-DRUM-BBBB",
};
const WRONG = CODE.nobody;

const at = (now: number, draw?: () => string) => ({ db, now: () => now, draw });
const auth = (uid: string) => ({ uid });
const lookUp = (uid: string, code: unknown, now = T0) => handleLookUpFriendCode(at(now), auth(uid), { code });
const exists = async (path: string) => (await db.doc(path).get()).exists;

/** A hit writes the limits doc, so it queues with parallel wrong guesses, but counts nothing. */
async function expectTouchedOnly(uid: string): Promise<void> {
  expect(Object.keys((await db.doc(`friend_code_limits/${uid}`).get()).data() ?? {})).toEqual(["looked_at"]);
}

async function addUser(uid: string, band: string | null, code?: string): Promise<void> {
  await db.doc(`users/${uid}`).set({ user_id: uid, display_name: `Gassy ${uid}`, avatar_id: "avatar-free" });
  await db.doc(`users/${uid}/private/account`).set({ is_anonymous: uid === "bob", ...(band === null ? {} : { age_band: band }) });
  if (code !== undefined) {
    await db.doc(`friend_codes/${code}`).set({ user_id: uid, created_at: Timestamp.fromMillis(T0) });
    await db.doc(`users/${uid}/private/friend_code`).set({ code, created_at: Timestamp.fromMillis(T0) });
  }
}

beforeAll(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
  app = initializeApp({ projectId: "demo-fartmap" }, "friend-code-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});
beforeEach(async () => {
  for (const name of ["users", "friend_codes", "friend_code_limits", "blocks"]) {
    await db.recursiveDelete(db.collection(name));
  }
  await addUser("alice", "AGE_18_PLUS", CODE.alice);
  await addUser("bob", "AGE_18_PLUS", CODE.bob);
  await addUser("teen", "AGE_13_17", CODE.teen);
  await addUser("teen2", "AGE_13_17", CODE.teen2);
  await addUser("fresh", "AGE_18_PLUS");
  logged.length = 0;
});

describe("getFriendCode", () => {
  it("creates a code once and returns the same one afterwards", async () => {
    const { code } = await handleGetFriendCode({ db }, auth("fresh"));

    expect(parseFriendCode(code)).toBe(code);
    expect((await db.doc(`friend_codes/${code}`).get()).data()?.user_id).toBe("fresh");
    expect((await db.doc("users/fresh/private/friend_code").get()).data()?.code).toBe(code);
    expect(await handleGetFriendCode({ db }, auth("fresh"))).toEqual({ code });
  });

  it("gives two parallel first calls one code", async () => {
    const results = await Promise.all([1, 2, 3].map(() => handleGetFriendCode({ db }, auth("fresh"))));

    expect(new Set(results.map((result) => result.code)).size).toBe(1);
    expect((await db.collection("friend_codes").where("user_id", "==", "fresh").get()).size).toBe(1);
  });

  it("draws again when a code is taken, and never takes someone else's", async () => {
    const draws = [CODE.alice, "MAGIC-LLAMA-3333"];

    expect(await handleGetFriendCode(at(T0, () => draws.shift() ?? ""), auth("fresh"))).toEqual({ code: "MAGIC-LLAMA-3333" });
    await expect(handleGetFriendCode(at(T0, () => CODE.alice), auth("bob2"))).rejects.toMatchObject({ code: "failed-precondition" });
    await db.doc("users/fresh/private/friend_code").delete();
    await expect(handleGetFriendCode(at(T0, () => CODE.alice), auth("fresh"))).rejects.toMatchObject({ code: "internal" });
    expect((await db.doc(`friend_codes/${CODE.alice}`).get()).data()?.user_id).toBe("alice");
  });

  it("needs a session and a passed age gate", async () => {
    await expect(handleGetFriendCode({ db }, undefined)).rejects.toMatchObject({ code: "unauthenticated" });
    await expect(handleGetFriendCode({ db }, auth("no-account"))).rejects.toMatchObject({ code: "failed-precondition" });
    expect(await exists("users/no-account/private/friend_code")).toBe(false);
  });
});

describe("resetFriendCode", () => {
  it("replaces the code; the old one leads nowhere at once", async () => {
    const result = await handleResetFriendCode(at(T0), auth("alice"));

    if (result.status !== "ok") throw new Error("expected a new code");
    expect(result.code).not.toBe(CODE.alice);
    expect(await lookUp("bob", CODE.alice)).toEqual({ status: "not_found" });
    expect(await lookUp("bob", result.code)).toMatchObject({ status: "found", user_id: "alice" });
    expect(await handleGetFriendCode({ db }, auth("alice"))).toEqual({ code: result.code });
  });

  it("allows three per 24 hours, counted from the first", async () => {
    for (const now of [T0, T0 + HOUR_MS, T0 + 2 * HOUR_MS]) {
      expect((await handleResetFriendCode(at(now), auth("alice"))).status).toBe("ok");
    }
    const { code } = await handleGetFriendCode({ db }, auth("alice"));

    expect(await handleResetFriendCode(at(T0 + DAY_MS - 1), auth("alice"))).toEqual({ status: "limited" });
    expect(await handleGetFriendCode({ db }, auth("alice"))).toEqual({ code });
    expect((await handleResetFriendCode(at(T0 + DAY_MS), auth("alice"))).status).toBe("ok");
  });

  it("needs a session and an account", async () => {
    await expect(handleResetFriendCode({ db }, undefined)).rejects.toMatchObject({ code: "unauthenticated" });
    await expect(handleResetFriendCode({ db }, auth("no-account"))).rejects.toMatchObject({ code: "failed-precondition" });
  });
});

describe("lookUpFriendCode", () => {
  it("finds an adult for an adult, a guest and a teen, with name and avatar only", async () => {
    const alice = { status: "found", user_id: "alice", display_name: "Gassy alice", avatar_id: "avatar-free" };
    for (const caller of ["bob", "teen"]) expect(await lookUp(caller, "loud taco 7k4q"), caller).toEqual(alice);
    expect(await lookUp("teen2", CODE.teen)).toMatchObject({ status: "found", user_id: "teen" });
    await expectTouchedOnly("bob");
  });

  it("answers wrong, blocked (either way), adult-to-teen and unknown-band codes alike, and counts each once", async () => {
    await addUser("odd", null, "ODD-ONION-CCCC");
    await db.doc("users/ghost/private/x").set({});
    await db.doc("friend_codes/SHY-SOCK-DDDD").set({ user_id: "ghost" });
    await db.doc("blocks/bob_alice").set({ blocker_id: "bob", blocked_id: "alice" });
    const cases: [string, string, string][] = [
      ["wrong", "fresh", WRONG],
      ["not a code", "fresh", "hello"],
      ["adult to teen", "fresh", CODE.teen],
      ["target band unknown", "fresh", "ODD-ONION-CCCC"],
      ["target profile gone", "fresh", "SHY-SOCK-DDDD"],
      ["I blocked them", "bob", CODE.alice],
      ["they blocked me", "alice", CODE.bob],
      ["my band unknown", "odd", CODE.alice],
    ];
    for (const [label, caller, code] of cases) {
      await db.doc(`friend_code_limits/${caller}`).delete();
      expect(await lookUp(caller, code), label).toEqual({ status: "not_found" });
      const limits = (await db.doc(`friend_code_limits/${caller}`).get()).data();
      expect([limits?.wrong_hour.count, limits?.wrong_day.count], label).toEqual([1, 1]);
    }
  });

  it("knows your own code and doesn't count it", async () => {
    expect(await lookUp("alice", CODE.alice)).toEqual({ status: "self" });
    expect(await lookUp("teen", CODE.teen)).toEqual({ status: "self" });
    await expectTouchedOnly("alice");
  });

  it("locks out after 10 wrong tries until an hour after the first, correct codes included", async () => {
    for (let i = 0; i < 10; i++) expect(await lookUp("bob", WRONG, T0 + i)).toEqual({ status: "not_found" });

    expect(await lookUp("bob", WRONG, T0 + 10)).toEqual({ status: "limited", retry: "hour" });
    expect(await lookUp("bob", CODE.alice, T0 + HOUR_MS - 1)).toEqual({ status: "limited", retry: "hour" });
    expect(await lookUp("bob", CODE.alice, T0 + HOUR_MS)).toMatchObject({ status: "found" });
    expect(await lookUp("alice", CODE.bob, T0 + 10)).toMatchObject({ status: "found" });
  });

  it("locks out after 30 wrong tries in 24 hours", async () => {
    for (let i = 0; i < 30; i++) {
      expect(await lookUp("bob", WRONG, T0 + Math.floor(i / 10) * HOUR_MS)).toEqual({ status: "not_found" });
    }

    expect(await lookUp("bob", CODE.alice, T0 + 5 * HOUR_MS)).toEqual({ status: "limited", retry: "day" });
    expect(await lookUp("bob", CODE.alice, T0 + DAY_MS)).toMatchObject({ status: "found" });
  });

  it("can't be outrun by parallel guesses", async () => {
    const codes = Array.from({ length: 14 }, (_, i) => (i % 5 === 4 ? CODE.alice : WRONG));
    const results = await Promise.allSettled(codes.map((code) => lookUp("bob", code)));

    const answered = results.filter((r) => r.status === "fulfilled" && r.value.status === "not_found").length;
    expect(answered).toBeLessThanOrEqual(10);
    expect((await db.doc("friend_code_limits/bob").get()).data()?.wrong_hour?.count ?? 0).toBe(answered);
  });

  it("rejects a missing session, a missing account and input that isn't text", async () => {
    await expect(handleLookUpFriendCode({ db }, undefined, { code: WRONG })).rejects.toMatchObject({ code: "unauthenticated" });
    await expect(lookUp("no-account", CODE.alice)).rejects.toMatchObject({ code: "failed-precondition" });
    for (const data of [undefined, null, "x", {}, { code: 7 }, { code: " " }, { code: "x".repeat(501) }]) {
      await expect(handleLookUpFriendCode({ db }, auth("bob"), data)).rejects.toMatchObject({ code: "invalid-argument" });
    }
  });
});

describe("privacy", () => {
  it("never logs a code or a uid", async () => {
    // Every draw is taken, so this one ends in the error log.
    await expect(handleGetFriendCode(at(T0, () => CODE.alice), auth("fresh"))).rejects.toMatchObject({ code: "internal" });
    const { code } = await handleGetFriendCode({ db }, auth("fresh"));
    await handleResetFriendCode({ db }, auth("alice"));
    await lookUp("bob", code);
    await lookUp("bob", WRONG);

    const text = JSON.stringify(logged);
    expect(logged.map(([event]) => event)).toEqual([
      "get_friend_code_failed", "get_friend_code_done", "reset_friend_code_done", "look_up_friend_code_done", "look_up_friend_code_done",
    ]);
    for (const secret of [code, CODE.alice, WRONG, "alice", "bob", "fresh", "teen"]) expect(text, secret).not.toContain(secret);
  });

  it("account deletion removes the code and the counters, and nobody else's", async () => {
    await lookUp("alice", WRONG);
    await lookUp("bob", WRONG);

    await deleteUserData(db, "alice");

    for (const path of [`friend_codes/${CODE.alice}`, "users/alice/private/friend_code", "friend_code_limits/alice"]) {
      expect(await exists(path), path).toBe(false);
    }
    for (const path of [`friend_codes/${CODE.bob}`, "users/bob/private/friend_code", "friend_code_limits/bob"]) {
      expect(await exists(path), path).toBe(true);
    }
    expect(await lookUp("bob", CODE.alice)).toEqual({ status: "not_found" });
    await expect(handleGetFriendCode({ db }, auth("alice"))).rejects.toMatchObject({ code: "failed-precondition" });
  });
});
