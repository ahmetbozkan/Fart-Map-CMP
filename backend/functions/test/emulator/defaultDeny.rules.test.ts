import { assertFails, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { afterAll, beforeAll, beforeEach, describe, it } from "vitest";
import { ALICE, BOB, anonymous, createEnv, seed, signedOut, user, type Data, type Db } from "./helpers";

// Collections no client may touch (DataContracts.md §3). The story that opens one moves it to its own rules test.

let env: RulesTestEnvironment;

const owned = { user_id: ALICE };

const CLOSED: Array<{ collection: string; id: string; data: Data }> = [
  { collection: "farts/f1/comments", id: "c1", data: { author_user_id: ALICE, text: "hi" } },
  { collection: "follow_push_windows", id: "w1", data: { extra_count: 0 } },
  { collection: "user_progress", id: ALICE, data: owned },
  { collection: "xp_events", id: "e1", data: owned },
  { collection: "achievements", id: "a1", data: { title: "First blast" } },
  { collection: "user_achievements", id: "alice_a1", data: owned },
  { collection: "challenges", id: "c1", data: { title: "Daily" } },
  { collection: "user_challenge_progress", id: "alice_c1", data: owned },
  { collection: "leaderboard_entries", id: "global_week_alice", data: owned },
  { collection: "function_runs", id: "k1", data: { status: "done" } },
  { collection: "reaction_push_windows", id: "w1", data: { extra_count: 0 } },
  { collection: "friend_codes", id: "LOUD-TACO-7K4Q", data: owned },
  { collection: "friend_code_limits", id: ALICE, data: owned },
  { collection: "unknown_collection", id: "x", data: owned },
];

const CALLERS: Array<[string, () => Db]> = [
  ["alice", () => user(env, ALICE)],
  ["bob", () => user(env, BOB)],
  ["anonymous", () => anonymous(env, "anon-1")],
  ["signed out", () => signedOut(env)],
];

/** Fails with the caller, operation and path when the rules let a call through. */
async function expectDenied(label: string, call: Promise<unknown>): Promise<void> {
  try {
    await assertFails(call);
  } catch (error) {
    throw new Error(`expected denied: ${label}`, { cause: error });
  }
}

beforeAll(async () => {
  env = await createEnv();
});
afterAll(async () => {
  await env.cleanup();
});
beforeEach(async () => {
  await env.clearFirestore();
  await seed(env, Object.fromEntries(CLOSED.map(({ collection, id, data }) => [`${collection}/${id}`, data])));
});

describe("closed collections (DataContracts §9.4, §9.5)", () => {
  it.each(CALLERS)("denies get, list, create, update and delete: %s", async (caller, dbFor) => {
    const db = dbFor();
    for (const { collection, id, data } of CLOSED) {
      const path = `${collection}/${id}`;
      await expectDenied(`${caller} get ${path}`, db.doc(path).get());
      await expectDenied(`${caller} list ${collection}`, db.collection(collection).get());
      await expectDenied(`${caller} create ${collection}/new-id`, db.doc(`${collection}/new-id`).set(data));
      await expectDenied(`${caller} update ${path}`, db.doc(path).update({ touched: true }));
      await expectDenied(`${caller} delete ${path}`, db.doc(path).delete());
    }
  });
});
