import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { afterAll, beforeAll, beforeEach, describe, it } from "vitest";
import { ALICE, BOB, CAROL, anonymous, createEnv, seed, serverNow, signedOut, user } from "./helpers";

// public_stats and follow_gates (other-profiles decisions 16 and 17, DataContracts §3.1b / §3.5c).
// ALICE and BOB are 18+, TEEN is 13-17 with a REQUEST gate, CAROL is 18+ with no gate doc.
const TEEN = "teen";
const TEEN2 = "teen2";

let env: RulesTestEnvironment;

beforeAll(async () => {
  env = await createEnv();
});
afterAll(async () => {
  await env.cleanup();
});

const stats = (uid: string) => ({
  user_id: uid, current_streak: 2, best_streak: 5, last_streak_day: "2026-12-16", fart_count: 9, country_count: 3,
});

beforeEach(async () => {
  await env.clearFirestore();
  await seed(env, {
    [`public_stats/${ALICE}`]: stats(ALICE),
    [`user_stats/${ALICE}`]: { ...stats(ALICE), reactions_received_count: 4 },
    [`users/${ALICE}/private/account`]: { age_band: "AGE_18_PLUS" },
    [`users/${BOB}/private/account`]: { age_band: "AGE_18_PLUS" },
    [`users/${TEEN}/private/account`]: { age_band: "AGE_13_17" },
    [`users/${TEEN2}/private/account`]: { age_band: "AGE_13_17" },
    [`follow_gates/${ALICE}`]: { mode: "OPEN" },
    [`follow_gates/${TEEN}`]: { mode: "REQUEST" },
  });
});

describe("public_stats (decision 16)", () => {
  it("lets any signed-in user read it: the owner, another adult, a teen, an anonymous session", async () => {
    await assertSucceeds(user(env, ALICE).doc(`public_stats/${ALICE}`).get());
    await assertSucceeds(user(env, BOB).doc(`public_stats/${ALICE}`).get());
    await assertSucceeds(user(env, TEEN).doc(`public_stats/${ALICE}`).get());
    await assertSucceeds(anonymous(env).doc(`public_stats/${ALICE}`).get());
  });

  it("denies a signed-out read", async () => {
    await assertFails(signedOut(env).doc(`public_stats/${ALICE}`).get());
  });

  it("denies every client write: create, update, delete, by the owner or anyone", async () => {
    for (const db of [user(env, ALICE), user(env, BOB), anonymous(env), signedOut(env)]) {
      await assertFails(db.doc(`public_stats/${ALICE}`).update({ fart_count: 999 }));
      await assertFails(db.doc(`public_stats/${ALICE}`).delete());
    }
    await assertFails(user(env, BOB).doc(`public_stats/${BOB}`).set(stats(BOB)));
    await assertFails(user(env, ALICE).doc(`public_stats/${ALICE}`).set(stats(ALICE)));
  });

  it("keeps user_stats owner-only", async () => {
    await assertSucceeds(user(env, ALICE).doc(`user_stats/${ALICE}`).get());
    await assertFails(user(env, BOB).doc(`user_stats/${ALICE}`).get());
  });
});

describe("follow_gates (decision 17)", () => {
  const gate = (db: ReturnType<typeof user>, uid: string) => db.doc(`follow_gates/${uid}`).get();

  it("lets an adult read an adult's OPEN gate", async () => {
    await assertSucceeds(gate(user(env, BOB), ALICE));
  });

  it("lets a teen read an OPEN gate and a teen's REQUEST gate", async () => {
    await assertSucceeds(gate(user(env, TEEN2), ALICE));
    await assertSucceeds(gate(user(env, TEEN2), TEEN));
  });

  it("lets an anonymous 18+ session read an OPEN gate", async () => {
    await seed(env, { "users/anon-1/private/account": { age_band: "AGE_18_PLUS" } });
    await assertSucceeds(gate(anonymous(env, "anon-1"), ALICE));
  });

  it("denies an adult reading a teen's REQUEST gate", async () => {
    await assertFails(gate(user(env, BOB), TEEN));
  });

  it("denies a viewer with no account doc reading a REQUEST gate (fails closed)", async () => {
    await assertFails(gate(user(env, CAROL), TEEN));
    await assertSucceeds(gate(user(env, CAROL), ALICE));
  });

  it("denies reading your own gate", async () => {
    await assertFails(gate(user(env, ALICE), ALICE));
    await assertFails(gate(user(env, TEEN), TEEN));
  });

  it("denies a read across a block, in either direction", async () => {
    await seed(env, { [`blocks/${BOB}_${ALICE}`]: { blocker_id: BOB, blocked_id: ALICE } });
    await assertFails(gate(user(env, BOB), ALICE));
    await assertFails(gate(user(env, ALICE), BOB));
    await seed(env, { [`blocks/${TEEN2}_${TEEN}`]: { blocker_id: TEEN2, blocked_id: TEEN } });
    await assertFails(gate(user(env, TEEN2), TEEN));
    await assertFails(gate(user(env, TEEN), TEEN2));
  });

  it("denies a missing gate doc", async () => {
    await assertFails(gate(user(env, BOB), CAROL));
  });

  it("denies a signed-out read", async () => {
    await assertFails(gate(signedOut(env), ALICE));
  });

  it("denies listing the collection", async () => {
    await assertFails(user(env, BOB).collection("follow_gates").get());
    await assertFails(user(env, BOB).collection("follow_gates").where("mode", "==", "OPEN").get());
  });

  it("denies every client write", async () => {
    await assertFails(user(env, BOB).doc(`follow_gates/${BOB}`).set({ mode: "OPEN", updated_at: serverNow() }));
    await assertFails(user(env, ALICE).doc(`follow_gates/${ALICE}`).update({ mode: "REQUEST" }));
    await assertFails(user(env, TEEN).doc(`follow_gates/${TEEN}`).update({ mode: "OPEN" }));
    await assertFails(user(env, ALICE).doc(`follow_gates/${ALICE}`).delete());
    await assertFails(user(env, BOB).doc(`follow_gates/${ALICE}`).delete());
    await assertFails(signedOut(env).doc(`follow_gates/${BOB}`).set({ mode: "OPEN" }));
  });
});
