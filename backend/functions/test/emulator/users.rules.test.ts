import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { afterAll, beforeAll, beforeEach, describe, it } from "vitest";
import firebase from "firebase/compat/app";
import {
  ALICE, BOB, FREE_AVATAR, FREE_SOUND, PAID_AVATAR, anonymous, catalog, createEnv, seed, serverNow, signedOut, user,
} from "./helpers";

let env: RulesTestEnvironment;

beforeAll(async () => {
  env = await createEnv();
});
afterAll(async () => {
  await env.cleanup();
});
beforeEach(async () => {
  await env.clearFirestore();
  await seed(env, catalog);
});

const profile = (uid: string, overrides: Record<string, unknown> = {}) => ({
  user_id: uid, display_name: "Gas Master", avatar_id: FREE_AVATAR, follower_count: 0, following_count: 0,
  is_following_list_public: false, created_at: serverNow(), updated_at: serverNow(), ...overrides,
});

const account = (overrides: Record<string, unknown> = {}) => ({
  age_band: "AGE_18_PLUS", linked_providers: [], is_anonymous: false, is_suspended: false,
  terms_version: 1, terms_accepted_at: serverNow(), created_at: serverNow(), updated_at: serverNow(), ...overrides,
});

/** An account from before the Terms were stored. */
const accountWithoutTerms = (overrides: Record<string, unknown> = {}) => {
  const doc: Record<string, unknown> = account(overrides);
  delete doc.terms_version;
  delete doc.terms_accepted_at;
  return doc;
};

describe("users: public profile (ADR-0025)", () => {
  it("allows creating your own profile with a free avatar", async () => {
    await assertSucceeds(user(env, ALICE).doc(`users/${ALICE}`).set(profile(ALICE, { bio: "Professional." })));
  });

  it("denies other users, private fields, counters, paid avatars and signed-out users", async () => {
    await assertFails(user(env, BOB).doc(`users/${ALICE}`).set(profile(ALICE)));
    await assertFails(user(env, ALICE).doc(`users/${ALICE}`).set(profile(ALICE, { age_band: "AGE_18_PLUS" })));
    await assertFails(user(env, ALICE).doc(`users/${ALICE}`).set(profile(ALICE, { follower_count: 100 })));
    await assertFails(user(env, ALICE).doc(`users/${ALICE}`).set(profile(ALICE, { avatar_id: PAID_AVATAR })));
    await assertFails(user(env, ALICE).doc(`users/${ALICE}`).set(profile(ALICE, { display_name: "" })));
    await assertFails(user(env, ALICE).doc(`users/${ALICE}`).set(profile(ALICE, { is_following_list_public: true })));
    await assertFails(signedOut(env).doc(`users/${ALICE}`).set(profile(ALICE)));
  });

  it("is readable by any signed-in user, not signed-out", async () => {
    await seed(env, { [`users/${ALICE}`]: profile(ALICE) });
    await assertSucceeds(user(env, BOB).doc(`users/${ALICE}`).get());
    await assertSucceeds(anonymous(env).doc(`users/${ALICE}`).get());
    await assertFails(signedOut(env).doc(`users/${ALICE}`).get());
  });

  it("the owner edits profile fields only", async () => {
    await seed(env, { [`users/${ALICE}`]: profile(ALICE) });
    const db = user(env, ALICE);
    await assertSucceeds(rename(db, "Captain Gas"));
    await assertFails(db.doc(`users/${ALICE}`).update({ follower_count: 9, updated_at: serverNow() }));
    await assertFails(db.doc(`users/${ALICE}`).update({ is_suspended: false, updated_at: serverNow() }));
    await assertFails(user(env, BOB).doc(`users/${ALICE}`).update({ display_name: "Hacked", updated_at: serverNow() }));
    await assertFails(db.doc(`users/${ALICE}`).delete());
  });

  // fart-detail decision 15: is_supporter is server-only (set from the entitlement by the store epic).
  it("is_supporter is never client-written, and anyone signed in reads it", async () => {
    const db = user(env, ALICE);
    await assertFails(db.doc(`users/${ALICE}`).set(profile(ALICE, { is_supporter: true })));
    await assertFails(db.doc(`users/${ALICE}`).set(profile(ALICE, { is_supporter: false })));
    await seed(env, { [`users/${ALICE}`]: profile(ALICE) });
    await assertFails(db.doc(`users/${ALICE}`).update({ is_supporter: true, updated_at: serverNow() }));
    await assertFails(anonymous(env).doc(`users/${ALICE}`).update({ is_supporter: true, updated_at: serverNow() }));
    await assertFails(signedOut(env).doc(`users/${ALICE}`).update({ is_supporter: true, updated_at: serverNow() }));
    await seed(env, { [`users/${BOB}`]: profile(BOB, { is_supporter: true }) });
    await assertSucceeds(user(env, ALICE).doc(`users/${BOB}`).get());
    await assertFails(user(env, BOB).doc(`users/${BOB}`).update({ is_supporter: false, updated_at: serverNow() }));
    await assertFails(user(env, ALICE).doc(`users/${BOB}`).update({ is_supporter: false, updated_at: serverNow() }));
    await assertFails(user(env, ALICE).doc(`users/${BOB}`).set(profile(BOB, { is_supporter: true })));
    await assertSucceeds(user(env, BOB).doc(`users/${BOB}`).update({ bio: "Supporting.", updated_at: serverNow() }));
  });

  it("a later-revoked avatar does not block editing other profile fields", async () => {
    await seed(env, {
      [`users/${ALICE}`]: profile(ALICE, { avatar_id: PAID_AVATAR }), // granted earlier, entitlement since revoked
    });
    const db = user(env, ALICE);
    await assertSucceeds(db.doc(`users/${ALICE}`).update({ bio: "Still here.", updated_at: serverNow() }));
    await assertFails(db.doc(`users/${ALICE}`).update({ avatar_id: "avatar-unknown", updated_at: serverNow() }));
  });

  // STORY-01-07-05 (Edit avatar): free and active, or owned (even after it was retired); nothing else.
  it("the owner switches to a free or owned avatar only", async () => {
    const OTHER_FREE = "avatar-free-2";
    const RETIRED_FREE = "avatar-free-retired";
    const RETIRED_OWNED = "avatar-paid-retired";
    const ANON = "anon-1";
    await seed(env, {
      [`cosmetic_items/${OTHER_FREE}`]: { item_id: OTHER_FREE, type: "AVATAR", is_free: true, is_active: true },
      [`cosmetic_items/${RETIRED_FREE}`]: { item_id: RETIRED_FREE, type: "AVATAR", is_free: true, is_active: false },
      [`cosmetic_items/${RETIRED_OWNED}`]: { item_id: RETIRED_OWNED, type: "AVATAR", is_free: false, is_active: false },
      [`users/${ALICE}`]: profile(ALICE),
      [`users/${BOB}`]: profile(BOB),
      [`users/${ANON}`]: profile(ANON),
      [`user_entitlements/${BOB}`]: {
        user_id: BOB,
        items: { [PAID_AVATAR]: { source: "PURCHASE" }, [RETIRED_OWNED]: { source: "PURCHASE" } },
      },
    });
    const change = (avatar: string) => ({ avatar_id: avatar, updated_at: serverNow() });
    const alice = user(env, ALICE).doc(`users/${ALICE}`);
    const bob = user(env, BOB).doc(`users/${BOB}`);

    await assertSucceeds(alice.update(change(OTHER_FREE)));
    await assertFails(alice.update(change(PAID_AVATAR))); // locked: not owned
    await assertFails(alice.update(change(RETIRED_FREE)));
    await assertFails(alice.update(change(FREE_SOUND))); // wrong type
    await assertFails(alice.update({ avatar_id: FREE_AVATAR })); // updated_at must move too
    await assertFails(alice.update({ avatar_id: 42, updated_at: serverNow() })); // not a string

    await assertSucceeds(bob.update(change(PAID_AVATAR)));
    await assertSucceeds(bob.update(change(RETIRED_OWNED)));

    await assertSucceeds(anonymous(env, ANON).doc(`users/${ANON}`).update(change(OTHER_FREE)));
    await assertFails(user(env, BOB).doc(`users/${ALICE}`).update(change(OTHER_FREE)));
    await assertFails(signedOut(env).doc(`users/${ALICE}`).update(change(OTHER_FREE)));
  });
});

describe("users: private account (ADR-0025)", () => {
  it("allows the owner to create it once, with anonymity matching the session", async () => {
    await assertSucceeds(user(env, ALICE).doc(`users/${ALICE}/private/account`).set(account()));
    await assertSucceeds(anonymous(env, "anon-1").doc("users/anon-1/private/account")
      .set(account({ is_anonymous: true, age_band: "AGE_13_17" })));
  });

  it("denies spoofed anonymity, providers, suspension, bad age bands and other users", async () => {
    await assertFails(anonymous(env, "anon-1").doc("users/anon-1/private/account").set(account({ is_anonymous: false })));
    await assertFails(user(env, ALICE).doc(`users/${ALICE}/private/account`).set(account({ is_anonymous: true })));
    await assertFails(user(env, ALICE).doc(`users/${ALICE}/private/account`).set(account({ linked_providers: ["google"] })));
    await assertFails(user(env, ALICE).doc(`users/${ALICE}/private/account`).set(account({ is_suspended: true })));
    await assertFails(user(env, ALICE).doc(`users/${ALICE}/private/account`).set(account({ age_band: "AGE_UNDER_13" })));
    await assertFails(user(env, BOB).doc(`users/${ALICE}/private/account`).set(account()));
    await assertFails(user(env, ALICE).doc(`users/${ALICE}/private/other`).set(account()));
  });

  it("takes the accepted Terms version with the server time, for accounts and guests", async () => {
    await assertSucceeds(user(env, ALICE).doc(`users/${ALICE}/private/account`).set(account({ terms_version: 2 })));
    await assertSucceeds(anonymous(env, "anon-1").doc("users/anon-1/private/account")
      .set(account({ is_anonymous: true })));
  });

  it("denies an account without an acceptance, half of one, a bad version and a client-made time", async () => {
    const doc = user(env, ALICE).doc(`users/${ALICE}/private/account`);
    const now = serverNow();
    await assertFails(doc.set(accountWithoutTerms()));
    await assertFails(anonymous(env, "anon-1").doc("users/anon-1/private/account")
      .set(accountWithoutTerms({ is_anonymous: true })));
    await assertFails(doc.set({ ...accountWithoutTerms(), terms_version: 1 }));
    await assertFails(doc.set({ ...accountWithoutTerms(), terms_accepted_at: now }));
    for (const version of [0, -1, 1.5, "1", null]) {
      await assertFails(doc.set(account({ terms_version: version, terms_accepted_at: now })));
    }
    await assertFails(doc.set(account({ terms_version: 1, terms_accepted_at: new Date(0) })));
    await assertFails(doc.set(account({ terms_version: 1, terms_accepted_at: null })));
  });

  it("an acceptance is never changed, added or removed by the client afterwards", async () => {
    const accepted = account({ terms_version: 1, terms_accepted_at: new Date(0) });
    await seed(env, {
      [`users/${ALICE}/private/account`]: accepted,
      [`users/${BOB}/private/account`]: accountWithoutTerms(),
    });
    const alice = user(env, ALICE).doc(`users/${ALICE}/private/account`);
    await assertFails(alice.update({ terms_version: 2 }));
    await assertFails(alice.update({ terms_accepted_at: serverNow() }));
    await assertFails(alice.set(account()));
    const gone = firebase.firestore.FieldValue.delete();
    await assertFails(alice.update({ terms_version: gone, terms_accepted_at: gone }));
    await assertFails(user(env, BOB).doc(`users/${BOB}/private/account`)
      .update({ terms_version: 1, terms_accepted_at: serverNow() }));
  });

  it("is readable by the owner only, never by other users (minor status stays private)", async () => {
    await seed(env, { [`users/${ALICE}/private/account`]: account({ age_band: "AGE_13_17" }) });
    await assertSucceeds(user(env, ALICE).doc(`users/${ALICE}/private/account`).get());
    await assertFails(user(env, BOB).doc(`users/${ALICE}/private/account`).get());
    await assertFails(signedOut(env).doc(`users/${ALICE}/private/account`).get());
  });

  it("is immutable from the client (age band set once; the rest is server-managed)", async () => {
    await seed(env, { [`users/${ALICE}/private/account`]: account() });
    const db = user(env, ALICE);
    await assertFails(db.doc(`users/${ALICE}/private/account`).update({ age_band: "AGE_13_17" }));
    await assertFails(db.doc(`users/${ALICE}/private/account`).delete());
  });
});

describe("users: friend code (add-friend, ADR-0036)", () => {
  const path = `users/${ALICE}/private/friend_code`;
  const code = { code: "LOUD-TACO-7K4Q", created_at: new Date(0) };

  it("is readable by its owner only, guests included", async () => {
    await seed(env, { [path]: code, "users/anon-1/private/friend_code": code });
    await assertSucceeds(user(env, ALICE).doc(path).get());
    await assertSucceeds(anonymous(env, "anon-1").doc("users/anon-1/private/friend_code").get());
    await assertFails(user(env, BOB).doc(path).get());
    await assertFails(anonymous(env, "anon-1").doc(path).get());
    await assertFails(signedOut(env).doc(path).get());
  });

  it("is never written by a client, the owner included", async () => {
    await assertFails(user(env, ALICE).doc(path).set({ ...code, created_at: serverNow() }));
    await seed(env, { [path]: code });
    await assertFails(user(env, ALICE).doc(path).update({ code: "BOLD-YETI-X2H7" }));
    await assertFails(user(env, ALICE).doc(path).delete());
    await assertFails(user(env, BOB).doc(path).set(code));
  });
});

// Edit-profile decisions 2, 6 and 7: a rename is 3–24 characters with no line break or edge space, stamps the rename
// guard in the same batch, and at most 3 happen per UTC day. The account's name-reset notice is cleared by the owner.
const today = () => Math.floor(Date.now() / 86_400_000);
const guardPath = (uid: string) => `users/${uid}/private/rename_guard`;

function rename(db: ReturnType<typeof user>, name: string, count = 1, uid = ALICE) {
  const batch = db.batch();
  batch.update(db.doc(`users/${uid}`), { display_name: name, updated_at: serverNow() });
  batch.set(db.doc(guardPath(uid)), { day: today(), count, updated_at: serverNow() });
  return batch.commit();
}

describe("users: renames (edit-profile)", () => {
  beforeEach(async () => {
    await seed(env, { [`users/${ALICE}`]: profile(ALICE) });
  });

  it("accepts 3–24 characters with the guard stamped in the same batch", async () => {
    const db = user(env, ALICE);
    await assertSucceeds(rename(db, "Gas"));
    await seed(env, { [guardPath(ALICE)]: { day: today() - 1, count: 3, updated_at: serverNow() } });
    await assertSucceeds(rename(db, "Twenty Four Characters 1"));
    await seed(env, { [guardPath(ALICE)]: { day: today() - 1, count: 3, updated_at: serverNow() } });
    await assertSucceeds(rename(db, "Captain 💨 Toot"));
  });

  it("denies too short, too long, line breaks, tabs and edge spaces", async () => {
    const db = user(env, ALICE);
    for (const bad of ["Yo", "Twenty Five Characters 12", "Line\nBreak", "Tab\tName", " Spaced", "Spaced ", ""]) {
      await assertFails(rename(db, bad));
    }
  });

  it("denies hidden characters: separators, zero-width, bidi overrides and controls", async () => {
    const db = user(env, ALICE);
    for (const bad of ["Gas\u2028King", "Gas\u202EKing", "Gas\u200BKing", "Gas\u2066King", "Gas\u0000King", "Gas\u007FKing"]) {
      await assertFails(rename(db, bad));
    }
    await assertSucceeds(rename(db, "Gas Kïng ñ"));
  });

  it("denies a rename without the guard, or with a guard from another request", async () => {
    const db = user(env, ALICE);
    await assertFails(db.doc(`users/${ALICE}`).update({ display_name: "Captain Toot", updated_at: serverNow() }));
    await seed(env, { [guardPath(ALICE)]: { day: today(), count: 1, updated_at: new Date(0) } });
    await assertFails(db.doc(`users/${ALICE}`).update({ display_name: "Captain Toot", updated_at: serverNow() }));
  });

  it("allows 3 renames a day, denies the 4th, and starts over on a new day", async () => {
    const db = user(env, ALICE);
    await assertSucceeds(rename(db, "Name One", 1));
    await assertSucceeds(rename(db, "Name Two", 2));
    await assertSucceeds(rename(db, "Name Three", 3));
    await assertFails(rename(db, "Name Four", 4));
    await assertFails(rename(db, "Name Four", 1)); // a reset count on the same day
    await seed(env, { [guardPath(ALICE)]: { day: today() - 1, count: 3, updated_at: serverNow() } });
    await assertSucceeds(rename(db, "New Day", 1));
    await seed(env, { [guardPath(ALICE)]: { day: today() - 1, count: 3, updated_at: serverNow() } });
    await assertFails(rename(db, "New Day", 4)); // a carried-over count on a new day
  });

  it("an avatar-only save needs no guard, even with an older long name", async () => {
    const long = "A Very Long Generated Display Name From Before";
    await seed(env, { [`users/${ALICE}`]: profile(ALICE, { display_name: long }) });
    await assertSucceeds(user(env, ALICE).doc(`users/${ALICE}`).update({ avatar_id: FREE_AVATAR, updated_at: serverNow() }));
  });

  it("the guard is the owner's: others, anonymous strangers and signed-out callers neither read nor write it", async () => {
    await seed(env, { [guardPath(ALICE)]: { day: today(), count: 1, updated_at: serverNow() } });
    await assertSucceeds(user(env, ALICE).doc(guardPath(ALICE)).get());
    await assertFails(user(env, BOB).doc(guardPath(ALICE)).get());
    await assertFails(anonymous(env).doc(guardPath(ALICE)).get());
    await assertFails(signedOut(env).doc(guardPath(ALICE)).get());
    await assertFails(rename(user(env, BOB), "Hacked Name", 2, ALICE));
    await assertFails(user(env, ALICE).doc(guardPath(ALICE)).delete());
    await assertFails(user(env, ALICE).doc(guardPath(ALICE)).set({ day: today(), count: 2, updated_at: serverNow(), x: 1 }));
  });

  it("the owner only clears the name-reset notice; setting it or other account fields stays server-only", async () => {
    await seed(env, { [`users/${ALICE}/private/account`]: account({ name_reset_notice: true }) });
    const db = user(env, ALICE);
    await assertFails(db.doc(`users/${ALICE}/private/account`).update({ name_reset_notice: false, is_suspended: true }));
    await assertFails(user(env, BOB).doc(`users/${ALICE}/private/account`).update({ name_reset_notice: false }));
    await assertSucceeds(db.doc(`users/${ALICE}/private/account`).update({ name_reset_notice: false }));
    await assertFails(db.doc(`users/${ALICE}/private/account`).update({ name_reset_notice: true }));
  });
});

describe("users: devices", () => {
  const device = (platform = "ANDROID") => ({ fcm_token: "token-abc", platform, updated_at: serverNow() });

  it("the owner reads, writes and deletes their devices", async () => {
    const db = user(env, ALICE);
    await assertSucceeds(db.doc(`users/${ALICE}/devices/d1`).set(device()));
    await assertSucceeds(db.doc(`users/${ALICE}/devices/d1`).get());
    await assertSucceeds(db.collection(`users/${ALICE}/devices`).get());
    await assertSucceeds(db.doc(`users/${ALICE}/devices/d1`).delete());
  });

  it("denies other users and invalid platforms", async () => {
    await assertFails(user(env, BOB).doc(`users/${ALICE}/devices/d1`).set(device()));
    await assertFails(user(env, ALICE).doc(`users/${ALICE}/devices/d1`).set(device("WINDOWS_PHONE")));
    await seed(env, { [`users/${ALICE}/devices/d1`]: { fcm_token: "t", platform: "IOS" } });
    await assertFails(user(env, BOB).doc(`users/${ALICE}/devices/d1`).get());
  });

  it("an anonymous owner creates, reads and deletes theirs", async () => {
    const doc = anonymous(env, "anon-1").doc("users/anon-1/devices/d1");
    await assertSucceeds(doc.set(device()));
    await assertSucceeds(doc.get());
    await assertSucceeds(doc.delete());
  });

  it("the owner overwrites with a new token, but cannot leave a doc incomplete", async () => {
    const doc = user(env, ALICE).doc(`users/${ALICE}/devices/d1`);
    await assertSucceeds(doc.set(device("IOS")));
    await assertSucceeds(doc.set({ ...device("IOS"), fcm_token: "token-new" }));
    // A write that drops a field, and a merge onto a doc that already lacks one.
    await assertFails(doc.set({ fcm_token: "token-new", updated_at: serverNow() }));
    await seed(env, { [`users/${ALICE}/devices/d2`]: { fcm_token: "t" } });
    await assertFails(user(env, ALICE).doc(`users/${ALICE}/devices/d2`)
      .set({ fcm_token: "token-new", updated_at: serverNow() }, { merge: true }));
  });

  it("denies signed-out callers", async () => {
    await seed(env, { [`users/${ALICE}/devices/d1`]: { fcm_token: "t", platform: "IOS" } });
    const db = signedOut(env);
    await assertFails(db.doc(`users/${ALICE}/devices/d1`).get());
    await assertFails(db.doc(`users/${ALICE}/devices/d2`).set(device()));
    await assertFails(db.doc(`users/${ALICE}/devices/d1`).delete());
    await assertFails(db.collection(`users/${ALICE}/devices`).get());
  });

  it("denies another user's update, delete and list", async () => {
    await seed(env, { [`users/${ALICE}/devices/d1`]: { fcm_token: "t", platform: "IOS" } });
    const db = user(env, BOB);
    await assertFails(db.doc(`users/${ALICE}/devices/d1`).update({ fcm_token: "stolen", updated_at: serverNow() }));
    await assertFails(db.doc(`users/${ALICE}/devices/d1`).delete());
    await assertFails(db.collection(`users/${ALICE}/devices`).get());
  });

  it("denies bad shapes and accepts a token at the length limit", async () => {
    const doc = user(env, ALICE).doc(`users/${ALICE}/devices/d1`);
    await assertFails(doc.set({ ...device(), label: "x" }));
    await assertFails(doc.set({ fcm_token: "token-abc", updated_at: serverNow() }));
    await assertFails(doc.set({ ...device(), updated_at: new Date() }));
    await assertFails(doc.set({ ...device(), fcm_token: "" }));
    await assertFails(doc.set({ ...device(), fcm_token: "x".repeat(4097) }));
    await assertFails(doc.set({ ...device(), fcm_token: 42 }));
    await assertSucceeds(doc.set({ ...device(), fcm_token: "x".repeat(4096) }));
  });
});

describe("user_stats: owner reads, server writes (STORY-01-07-04)", () => {
  const stats = { user_id: ALICE, fart_count: 3, reactions_received_count: 2, days_active_count: 1 };

  it("the owner reads their own counters", async () => {
    await seed(env, { [`user_stats/${ALICE}`]: stats });
    await assertSucceeds(user(env, ALICE).doc(`user_stats/${ALICE}`).get());
    await assertSucceeds(anonymous(env, ALICE).doc(`user_stats/${ALICE}`).get());
  });

  it("denies other users, anonymous strangers and signed-out reads, and every list", async () => {
    await seed(env, { [`user_stats/${ALICE}`]: stats });
    await assertFails(user(env, BOB).doc(`user_stats/${ALICE}`).get());
    await assertFails(anonymous(env, "anon-1").doc(`user_stats/${ALICE}`).get());
    await assertFails(signedOut(env).doc(`user_stats/${ALICE}`).get());
    await assertFails(user(env, BOB).collection("user_stats").get());
  });

  it("denies every client write, the owner's included", async () => {
    await assertFails(user(env, ALICE).doc(`user_stats/${ALICE}`).set(stats));
    await seed(env, { [`user_stats/${ALICE}`]: stats });
    for (const db of [user(env, ALICE), user(env, BOB), signedOut(env)]) {
      await assertFails(db.doc(`user_stats/${ALICE}`).update({ fart_count: 999 }));
      await assertFails(db.doc(`user_stats/${ALICE}`).delete());
    }
  });
});

describe("account_deletions: server only (STORY-01-07-03)", () => {
  it("denies every client, the deleted user included", async () => {
    await seed(env, { [`account_deletions/${ALICE}`]: { expire_at: new Date() } });
    for (const db of [user(env, ALICE), user(env, BOB), anonymous(env, ALICE), signedOut(env)]) {
      await assertFails(db.doc(`account_deletions/${ALICE}`).get());
      await assertFails(db.doc(`account_deletions/${ALICE}`).set({ expire_at: new Date() }));
      await assertFails(db.doc(`account_deletions/${ALICE}`).delete());
      await assertFails(db.collection("account_deletions").get());
    }
  });
});

// Settings-safety decision 1: the owner's push switches. An absent switch means on; only the owner sees them.
describe("users: notification choices", () => {
  const prefsPath = `users/${ALICE}/private/notification_prefs`;

  it("the owner creates it with one switch and merges the other", async () => {
    const doc = user(env, ALICE).doc(prefsPath);
    await assertSucceeds(doc.set({ reactions: false, updated_at: serverNow() }, { merge: true }));
    await assertSucceeds(doc.set({ follows: false, updated_at: serverNow() }, { merge: true }));
    await assertSucceeds(doc.set({ reactions: true, updated_at: serverNow() }, { merge: true }));
    await assertSucceeds(doc.get());
  });

  it("a guest writes and reads their own", async () => {
    const doc = anonymous(env, "guest-1").doc("users/guest-1/private/notification_prefs");
    await assertSucceeds(doc.set({ follows: false, updated_at: serverNow() }, { merge: true }));
    await assertSucceeds(doc.get());
  });

  it("denies other users, anonymous strangers and signed-out callers", async () => {
    await seed(env, { [prefsPath]: { reactions: false, updated_at: serverNow() } });
    for (const db of [user(env, BOB), anonymous(env), signedOut(env)]) {
      await assertFails(db.doc(prefsPath).get());
      await assertFails(db.doc(prefsPath).set({ reactions: true, updated_at: serverNow() }));
    }
  });

  it("denies non-booleans, extra fields, a client time, a missing time and a delete", async () => {
    const doc = user(env, ALICE).doc(prefsPath);
    await assertFails(doc.set({ reactions: "off", updated_at: serverNow() }));
    await assertFails(doc.set({ follows: null, updated_at: serverNow() }));
    await assertFails(doc.set({ reactions: false, marketing: true, updated_at: serverNow() }));
    await assertFails(doc.set({ reactions: false, updated_at: new Date(0) }));
    await assertFails(doc.set({ reactions: false }));
    await assertSucceeds(doc.set({ reactions: false, updated_at: serverNow() }));
    // The same on an existing doc, which goes through the update rule.
    await assertFails(doc.set({ reactions: "off", updated_at: serverNow() }, { merge: true }));
    await assertFails(doc.set({ marketing: true, updated_at: serverNow() }, { merge: true }));
    await assertFails(doc.set({ reactions: true, updated_at: new Date(0) }, { merge: true }));
    await assertFails(doc.set({ reactions: true }, { merge: true }));
    await assertFails(doc.delete());
  });
});
