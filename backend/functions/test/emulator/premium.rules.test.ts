import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import firebase from "firebase/compat/app";
import { afterAll, beforeAll, beforeEach, describe, it } from "vitest";
import {
  ALICE, BOB, FREE_AVATAR, PAID_AVATAR, PAID_SOUND, anonymous, catalog, createEnv, createFart, newFart, seed, serverNow,
  signedOut, user, type Data,
} from "./helpers";

// The all-access subscription in cosmeticAllowed (ADR-0028, monetization-plumbing decision 2; DataContracts §5 rule
// 9): premium_active with a future premium_expires_at unlocks every active paid avatar and sound, for farts and the
// profile avatar. Purchased items and the deny cases without premium stay in farts/users.rules.test.ts.

const Timestamp = firebase.firestore.Timestamp;
let env: RulesTestEnvironment;
const RETIRED_PAID = "avatar-paid-retired";
const ANON = "anon-1";
const HOUR = 60 * 60 * 1000;

const account = { age_band: "AGE_18_PLUS", linked_providers: [], is_anonymous: false, is_suspended: false };
const profile = (uid: string, overrides: Data = {}): Data => ({
  user_id: uid, display_name: "Sneaky Bean 42", avatar_id: FREE_AVATAR, follower_count: 0, following_count: 0,
  is_following_list_public: false, created_at: serverNow(), updated_at: serverNow(), ...overrides,
});
const entitlements = (uid: string, premium: boolean, expiresInMs: number | null, items: Data = {}): Data => ({
  user_id: uid,
  items,
  premium_active: premium,
  premium_expires_at: expiresInMs === null ? null : Timestamp.fromMillis(Date.now() + expiresInMs),
  updated_at: Timestamp.now(),
});

beforeAll(async () => {
  env = await createEnv();
});
afterAll(async () => {
  await env.cleanup();
});
beforeEach(async () => {
  await env.clearFirestore();
  await seed(env, {
    ...catalog,
    [`cosmetic_items/${RETIRED_PAID}`]: { item_id: RETIRED_PAID, type: "AVATAR", is_free: false, is_active: false },
    [`users/${ALICE}/private/account`]: account,
    [`users/${BOB}/private/account`]: account,
    [`users/${ANON}/private/account`]: { ...account, is_anonymous: true },
  });
});

describe("premium: farts (all-access subscription)", () => {
  it("an active subscriber may use any active paid avatar and sound", async () => {
    await seed(env, { [`user_entitlements/${ALICE}`]: entitlements(ALICE, true, HOUR) });
    const db = user(env, ALICE);
    await assertSucceeds(createFart(db, "f1", newFart("f1", ALICE, { avatar_id: PAID_AVATAR })));
    await assertSucceeds(createFart(db, "f2", newFart("f2", ALICE, { avatar_id: PAID_AVATAR, sound_id: PAID_SOUND })));
  });

  it("a guest (anonymous) subscriber gets the same (RevenueCat user id = uid, ADR-0016)", async () => {
    await seed(env, { [`user_entitlements/${ANON}`]: entitlements(ANON, true, HOUR) });
    await assertSucceeds(createFart(anonymous(env, ANON), "f1", newFart("f1", ANON, { sound_id: PAID_SOUND })));
  });

  it("denies once the period has ended, even if the flag was never cleared (missed expiry event)", async () => {
    await seed(env, { [`user_entitlements/${ALICE}`]: entitlements(ALICE, true, -HOUR) });
    await assertFails(createFart(user(env, ALICE), "f1", newFart("f1", ALICE, { avatar_id: PAID_AVATAR })));
  });

  it("denies an active flag without a period end, and a flag set to false", async () => {
    await seed(env, { [`user_entitlements/${ALICE}`]: entitlements(ALICE, true, null) });
    await assertFails(createFart(user(env, ALICE), "f1", newFart("f1", ALICE, { avatar_id: PAID_AVATAR })));
    await seed(env, { [`user_entitlements/${ALICE}`]: entitlements(ALICE, false, HOUR) });
    await assertFails(createFart(user(env, ALICE), "f1", newFart("f1", ALICE, { avatar_id: PAID_AVATAR })));
  });

  it("does not cover retired items, unknown items or the wrong type", async () => {
    await seed(env, { [`user_entitlements/${ALICE}`]: entitlements(ALICE, true, HOUR) });
    const db = user(env, ALICE);
    await assertFails(createFart(db, "f1", newFart("f1", ALICE, { avatar_id: RETIRED_PAID })));
    await assertFails(createFart(db, "f1", newFart("f1", ALICE, { avatar_id: "avatar-unknown" })));
    await assertFails(createFart(db, "f1", newFart("f1", ALICE, { avatar_id: PAID_SOUND })));
  });

  it("keeps a purchased item usable after the subscription lapses, retired or not", async () => {
    await seed(env, {
      [`user_entitlements/${ALICE}`]: entitlements(ALICE, false, null, {
        [PAID_AVATAR]: { source: "PURCHASE" },
        [RETIRED_PAID]: { source: "PURCHASE" },
      }),
    });
    const db = user(env, ALICE);
    await assertSucceeds(createFart(db, "f1", newFart("f1", ALICE, { avatar_id: PAID_AVATAR })));
    await assertSucceeds(createFart(db, "f2", newFart("f2", ALICE, { avatar_id: RETIRED_PAID })));
  });

  it("one user's subscription never unlocks items for another", async () => {
    await seed(env, { [`user_entitlements/${BOB}`]: entitlements(BOB, true, HOUR) });
    await assertFails(createFart(user(env, ALICE), "f1", newFart("f1", ALICE, { avatar_id: PAID_AVATAR })));
  });
});

describe("premium: profile avatar", () => {
  it("an active subscriber may create a profile with, and switch to, a paid avatar; a lapsed one may not", async () => {
    await seed(env, { [`user_entitlements/${ALICE}`]: entitlements(ALICE, true, HOUR) });
    await assertSucceeds(user(env, ALICE).doc(`users/${ALICE}`).set(profile(ALICE, { avatar_id: PAID_AVATAR })));

    await seed(env, {
      [`users/${BOB}`]: profile(BOB),
      [`user_entitlements/${BOB}`]: entitlements(BOB, true, -HOUR),
    });
    await assertFails(user(env, BOB).doc(`users/${BOB}`).update({ avatar_id: PAID_AVATAR, updated_at: serverNow() }));
  });

  it("the supporter badge stays server-only for subscribers too", async () => {
    await seed(env, {
      [`users/${ALICE}`]: profile(ALICE),
      [`user_entitlements/${ALICE}`]: entitlements(ALICE, true, HOUR),
    });
    await assertFails(user(env, ALICE).doc(`users/${ALICE}`).update({ is_supporter: true, updated_at: serverNow() }));
  });
});

describe("premium: the entitlement doc itself", () => {
  it("is readable by its owner only and never client-written, premium fields included", async () => {
    await seed(env, { [`user_entitlements/${ALICE}`]: entitlements(ALICE, false, null) });
    await assertSucceeds(user(env, ALICE).doc(`user_entitlements/${ALICE}`).get());
    await assertFails(user(env, BOB).doc(`user_entitlements/${ALICE}`).get());
    await assertFails(signedOut(env).doc(`user_entitlements/${ALICE}`).get());
    await assertFails(user(env, ALICE).doc(`user_entitlements/${ALICE}`).update({
      premium_active: true, premium_expires_at: Timestamp.fromMillis(Date.now() + HOUR),
    }));
    await assertFails(anonymous(env, ANON).doc(`user_entitlements/${ANON}`).set(entitlements(ANON, true, HOUR)));
  });
});
