import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import firebase from "firebase/compat/app";
import { afterAll, beforeAll, beforeEach, describe, it } from "vitest";
import {
  ALICE, BOB, FREE_AVATAR, PAID_AVATAR, PAID_SOUND, PRECISE, anonymous, catalog, createEnv, createFart, newFart, seed,
  serverNow, signedOut, user, type Data,
} from "./helpers";

// The rewarded-ad token path of a fart create (ADR-0017, DataContracts §3.15 and §5 rule 9).

const Timestamp = firebase.firestore.Timestamp;
const HOUR = 60 * 60 * 1000;
const ANON = "anon-1";
const RETIRED = "avatar-retired";
let env: RulesTestEnvironment;

const token = (id: string, itemId: string, overrides: Data = {}): Data => ({
  token_id: id, item_id: itemId, issued_at: Timestamp.now(), expires_at: Timestamp.fromMillis(Date.now() + HOUR),
  consumed_by_fart_id: null, ...overrides,
});
const account = { age_band: "AGE_18_PLUS", linked_providers: [], is_anonymous: false, is_suspended: false };
const AVATAR_TOKEN = { ...PRECISE, avatar_unlock_token_id: "tokA" };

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
    [`cosmetic_items/${RETIRED}`]: { item_id: RETIRED, type: "AVATAR", is_free: false, is_active: false },
    [`users/${ALICE}/private/account`]: account,
    [`users/${BOB}/private/account`]: account,
    [`users/${ANON}/private/account`]: { ...account, is_anonymous: true },
    [`rewarded_unlocks/${ALICE}/tokens/tokA`]: token("tokA", PAID_AVATAR),
    [`rewarded_unlocks/${ALICE}/tokens/tokS`]: token("tokS", PAID_SOUND),
    [`rewarded_unlocks/${ANON}/tokens/tokA`]: token("tokA", PAID_AVATAR),
  });
});

const paidAvatarFart = (id: string, author = ALICE) => newFart(id, author, { avatar_id: PAID_AVATAR });

describe("unlock tokens: allowed", () => {
  it("a token named in the private location unlocks its item, for accounts and guests", async () => {
    await assertSucceeds(createFart(user(env, ALICE), "f1", paidAvatarFart("f1"), AVATAR_TOKEN));
    await assertSucceeds(createFart(anonymous(env, ANON), "f2", paidAvatarFart("f2", ANON), AVATAR_TOKEN));
  });

  it("two tokens unlock an avatar and a sound on one PUBLIC fart (the largest read budget)", async () => {
    // Entitlements exist but don't cover the items, so every document of the create path is read.
    await seed(env, { [`user_entitlements/${ALICE}`]: { user_id: ALICE, items: {}, premium_active: false } });
    await seed(env, { [`users/${ALICE}/private/log_guard`]: { last_fart_at: Timestamp.fromMillis(Date.now() - HOUR), last_fart_id: "f0" } });
    await assertSucceeds(createFart(
      user(env, ALICE), "f1", newFart("f1", ALICE, { avatar_id: PAID_AVATAR, sound_id: PAID_SOUND }),
      { ...AVATAR_TOKEN, sound_unlock_token_id: "tokS" }, { resetGuard: false },
    ));
  });

  it("a token for the avatar combines with an owned sound (entitlements and a token read)", async () => {
    await seed(env, {
      [`user_entitlements/${ALICE}`]: { user_id: ALICE, items: { [PAID_SOUND]: { source: "PURCHASE" } }, premium_active: false },
      [`users/${ALICE}/private/log_guard`]: { last_fart_at: Timestamp.fromMillis(Date.now() - HOUR), last_fart_id: "f0" },
    });
    await assertSucceeds(createFart(
      user(env, ALICE), "f1", newFart("f1", ALICE, { avatar_id: PAID_AVATAR, sound_id: PAID_SOUND }), AVATAR_TOKEN, { resetGuard: false },
    ));
  });

  it("a fart without paid items may leave the token fields out or null", async () => {
    await assertSucceeds(createFart(user(env, ALICE), "f1", newFart("f1", ALICE)));
    await assertSucceeds(createFart(user(env, ALICE), "f2", newFart("f2", ALICE),
      { ...PRECISE, avatar_unlock_token_id: null, sound_unlock_token_id: null }));
  });
});

describe("unlock tokens: denied", () => {
  it("without naming the token, or with one that doesn't exist or is malformed", async () => {
    const db = user(env, ALICE);
    await assertFails(createFart(db, "f1", paidAvatarFart("f1")));
    for (const id of ["nope", "a/b", "", 7]) {
      await assertFails(createFart(db, "f1", paidAvatarFart("f1"), { ...PRECISE, avatar_unlock_token_id: id }));
      await assertFails(createFart(db, "f1", newFart("f1", ALICE), { ...PRECISE, avatar_unlock_token_id: id === "nope" ? {} : id }));
    }
  });

  it("consumed or expired tokens", async () => {
    const db = user(env, ALICE);
    await seed(env, { [`rewarded_unlocks/${ALICE}/tokens/tokA`]: token("tokA", PAID_AVATAR, { consumed_by_fart_id: "f0" }) });
    await assertFails(createFart(db, "f1", paidAvatarFart("f1"), AVATAR_TOKEN));
    await seed(env, {
      [`rewarded_unlocks/${ALICE}/tokens/tokA`]: token("tokA", PAID_AVATAR, { expires_at: Timestamp.fromMillis(Date.now() - 1000) }),
    });
    await assertFails(createFart(db, "f1", paidAvatarFart("f1"), AVATAR_TOKEN));
  });

  it("a named token must be valid even when the item is owned, so it is never spent for nothing", async () => {
    await seed(env, { [`user_entitlements/${ALICE}`]: { user_id: ALICE, items: { [PAID_AVATAR]: { source: "PURCHASE" } }, premium_active: false } });
    await assertFails(createFart(user(env, ALICE), "f1", paidAvatarFart("f1"), { ...PRECISE, avatar_unlock_token_id: "tokS" }));
    await assertSucceeds(createFart(user(env, ALICE), "f1", paidAvatarFart("f1")));
  });

  it("another item, the wrong slot, a retired item, or another user's token", async () => {
    const db = user(env, ALICE);
    await assertFails(createFart(db, "f1", paidAvatarFart("f1"), { ...PRECISE, avatar_unlock_token_id: "tokS" }));
    await assertFails(createFart(db, "f1", paidAvatarFart("f1"), { ...PRECISE, sound_unlock_token_id: "tokA" }));
    await assertFails(createFart(db, "f1", newFart("f1", ALICE, { avatar_id: PAID_SOUND }), { ...PRECISE, avatar_unlock_token_id: "tokS" }));
    await seed(env, { [`rewarded_unlocks/${ALICE}/tokens/tokR`]: token("tokR", RETIRED) });
    await assertFails(createFart(db, "f1", newFart("f1", ALICE, { avatar_id: RETIRED }), { ...PRECISE, avatar_unlock_token_id: "tokR" }));
    await assertFails(createFart(user(env, BOB), "f1", paidAvatarFart("f1", BOB), AVATAR_TOKEN));
    await assertFails(createFart(signedOut(env), "f1", paidAvatarFart("f1"), AVATAR_TOKEN));
  });

  it("the same checks for a sound: consumed, expired, wrong item, the avatar's slot", async () => {
    const db = user(env, ALICE);
    const fart = newFart("f1", ALICE, { sound_id: PAID_SOUND });
    const withSound = (id: string) => ({ ...PRECISE, sound_unlock_token_id: id });
    await assertFails(createFart(db, "f1", fart));
    await assertFails(createFart(db, "f1", fart, withSound("tokA")));
    await assertFails(createFart(db, "f1", fart, { ...PRECISE, avatar_unlock_token_id: "tokS" }));
    await seed(env, {
      [`rewarded_unlocks/${ALICE}/tokens/used`]: token("used", PAID_SOUND, { consumed_by_fart_id: "f0" }),
      [`rewarded_unlocks/${ALICE}/tokens/old`]: token("old", PAID_SOUND, { expires_at: Timestamp.fromMillis(Date.now() - 1000) }),
    });
    await assertFails(createFart(db, "f1", fart, withSound("used")));
    await assertFails(createFart(db, "f1", fart, withSound("old")));
    await assertSucceeds(createFart(db, "f1", fart, withSound("tokS")));
  });

  it("nobody else writes tokens either: guest, another user, signed out", async () => {
    await assertFails(anonymous(env, ANON).doc(`rewarded_unlocks/${ANON}/tokens/mine`).set(token("mine", PAID_AVATAR)));
    await assertFails(user(env, BOB).doc(`rewarded_unlocks/${ALICE}/tokens/mine`).set(token("mine", PAID_AVATAR)));
    await assertFails(signedOut(env).doc(`rewarded_unlocks/${ALICE}/tokens/mine`).set(token("mine", PAID_AVATAR)));
  });

  it("a token never sets the profile avatar", async () => {
    await seed(env, { [`users/${ALICE}`]: { user_id: ALICE, display_name: "Sneaky Bean 42", avatar_id: FREE_AVATAR, is_following_list_public: false } });
    await assertFails(user(env, ALICE).doc(`users/${ALICE}`).update({ avatar_id: PAID_AVATAR, updated_at: serverNow() }));
  });

  it("the owner can't issue, extend or reset a token", async () => {
    const db = user(env, ALICE);
    await assertFails(db.doc(`rewarded_unlocks/${ALICE}/tokens/mine`).set(token("mine", PAID_AVATAR)));
    await assertFails(db.doc(`rewarded_unlocks/${ALICE}/tokens/tokA`).update({ expires_at: Timestamp.fromMillis(Date.now() + 99 * HOUR) }));
    await assertFails(db.doc(`rewarded_unlocks/${ALICE}/tokens/tokA`).update({ consumed_by_fart_id: null }));
  });
});
