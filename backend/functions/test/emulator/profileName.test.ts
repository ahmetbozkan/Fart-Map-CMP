import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { resetBannedTermsCache } from "../../src/triggers/fartBannedTerm";
import { handleProfileName } from "../../src/triggers/profileName";

// Admin SDK against the Firestore emulator (FIRESTORE_EMULATOR_HOST is set by `firebase emulators:exec`).
let app: App;
let db: Firestore;

beforeAll(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
  app = initializeApp({ projectId: "demo-fartmap" }, "profile-name-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});
beforeEach(async () => {
  for (const collection of ["function_runs", "users", "app_config"]) {
    await db.recursiveDelete(db.collection(collection));
  }
  resetBannedTermsCache();
});

const DIRTY = "Captain c.u.n.t";
const CLEAN = "Captain Toot";
const GENERATED = "Zesty Tuba 12";

async function seedProfile(uid: string, name: string) {
  const data = { user_id: uid, display_name: name, avatar_id: "avatar_free_bean" };
  await db.doc(`users/${uid}`).set(data);
  await db.doc(`users/${uid}/private/account`).set({ age_band: "AGE_18_PLUS", is_suspended: false });
  return data;
}

const profile = async (uid: string) => (await db.doc(`users/${uid}`).get()).data();
const account = async (uid: string) => (await db.doc(`users/${uid}/private/account`).get()).data();

describe("onProfileNameWritten (edit-profile decision 7)", () => {
  it("swaps a banned name for a generated one and leaves the owner a notice", async () => {
    const after = await seedProfile("alice", DIRTY);
    const outcome = await handleProfileName(db, "evt-1", "alice", { display_name: CLEAN }, after, Date.now(),
      undefined, () => GENERATED);

    expect(outcome).toBe("reset");
    expect(await profile("alice")).toMatchObject({ display_name: GENERATED });
    expect(await account("alice")).toMatchObject({ name_reset_notice: true, age_band: "AGE_18_PLUS" });
  });

  it("checks a newly created profile too", async () => {
    const after = await seedProfile("bob", DIRTY);
    expect(await handleProfileName(db, "evt-2", "bob", undefined, after, Date.now(), undefined, () => GENERATED))
      .toBe("reset");
  });

  it("leaves a clean name and the account untouched", async () => {
    const after = await seedProfile("carol", CLEAN);
    expect(await handleProfileName(db, "evt-3", "carol", { display_name: "Old Name" }, after)).toBe("clean");
    expect(await profile("carol")).toMatchObject({ display_name: CLEAN });
    expect((await account("carol"))?.name_reset_notice).toBeUndefined();
  });

  it("skips writes that don't change the name, and deletions", async () => {
    const after = await seedProfile("dave", DIRTY);
    expect(await handleProfileName(db, "evt-4", "dave", { display_name: DIRTY }, after)).toBe("skipped_event");
    expect(await handleProfileName(db, "evt-5", "dave", after, undefined)).toBe("skipped_event");
    expect(await profile("dave")).toMatchObject({ display_name: DIRTY });
  });

  it("judges the stored name: a name already fixed again is left alone", async () => {
    await seedProfile("erin", CLEAN);
    expect(await handleProfileName(db, "evt-6", "erin", undefined, { display_name: DIRTY })).toBe("clean");
    expect(await profile("erin")).toMatchObject({ display_name: CLEAN });
  });

  it("never creates a partial account doc: without one the name is reset with no notice", async () => {
    await db.doc("users/gail").set({ user_id: "gail", display_name: DIRTY, avatar_id: "avatar_free_bean" });
    expect(await handleProfileName(db, "evt-8", "gail", undefined, { display_name: DIRTY }, Date.now(), undefined,
      () => GENERATED)).toBe("reset");
    expect(await profile("gail")).toMatchObject({ display_name: GENERATED });
    expect((await db.doc("users/gail/private/account").get()).exists).toBe(false);
  });

  it("skips a generated name that holds a banned term", async () => {
    const after = await seedProfile("hank", DIRTY);
    const names = [DIRTY, DIRTY, GENERATED];
    expect(await handleProfileName(db, "evt-9", "hank", undefined, after, Date.now(), undefined,
      () => names.shift() ?? GENERATED)).toBe("reset");
    expect(await profile("hank")).toMatchObject({ display_name: GENERATED });
  });

  it("runs once per event", async () => {
    const after = await seedProfile("finn", DIRTY);
    let calls = 0;
    const generate = () => `Zesty Tuba ${10 + calls++}`;
    expect(await handleProfileName(db, "evt-7", "finn", undefined, after, Date.now(), undefined, generate)).toBe("reset");
    expect(await handleProfileName(db, "evt-7", "finn", undefined, after, Date.now(), undefined, generate))
      .toBe("skipped_duplicate");
    expect(calls).toBe(1);
  });
});
