import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { ALICE, BOB, CAROL, anonymous, createEnv, seed, signedOut, storedFart, user, type Db } from "./helpers";

// "Farts by author" (other-profiles decision 18, DataContracts §5.2): a viewer lists one author's visible farts.
// ALICE is the author. BOB follows her (APPROVED), CAROL has a PENDING request, DAVE follows nobody, ERIN follows her
// but is blocked, FRED follows her and has blocked her.
const DAVE = "dave";
const ERIN = "erin";
const FRED = "fred";

let env: RulesTestEnvironment;

beforeAll(async () => {
  env = await createEnv();
});
afterAll(async () => {
  await env.cleanup();
});

const edge = (from: string, status: string) => ({
  [`follow_relationships/${from}_${ALICE}`]: { from_user_id: from, to_user_id: ALICE, status, from_minor: false },
});

beforeEach(async () => {
  await env.clearFirestore();
  await seed(env, {
    "farts/pub": storedFart("pub", ALICE, { timestamp_epoch_ms: 3 }),
    "farts/fol": storedFart("fol", ALICE, { visibility_mode: "FOLLOWERS", timestamp_epoch_ms: 2 }),
    "farts/priv": storedFart("priv", ALICE, { visibility_mode: "PRIVATE", timestamp_epoch_ms: 1 }),
    "farts/fol-hidden": storedFart("fol-hidden", ALICE, { visibility_mode: "FOLLOWERS", is_hidden: true }),
    "farts/fol-removed": storedFart("fol-removed", ALICE, { visibility_mode: "FOLLOWERS", is_removed: true }),
    "farts/pub-hidden": storedFart("pub-hidden", ALICE, { is_hidden: true }),
    "farts/other": storedFart("other", CAROL, { visibility_mode: "FOLLOWERS" }),
    ...edge(BOB, "APPROVED"), ...edge(CAROL, "PENDING"), ...edge(ERIN, "APPROVED"), ...edge(FRED, "APPROVED"),
    [`blocks/${ALICE}_${ERIN}`]: { blocker_id: ALICE, blocked_id: ERIN },
    [`blocks/${FRED}_${ALICE}`]: { blocker_id: FRED, blocked_id: ALICE },
  });
});

/** Single query: both visible modes, newest first (needs the existing author + hidden + removed + visibility + time index). */
const combined = (db: Db) => db.collection("farts")
  .where("author_user_id", "==", ALICE)
  .where("visibility_mode", "in", ["PUBLIC", "FOLLOWERS"])
  .where("is_hidden", "==", false)
  .where("is_removed", "==", false)
  .orderBy("timestamp_epoch_ms", "desc")
  .get();

const byMode = (db: Db, mode: string) => db.collection("farts")
  .where("author_user_id", "==", ALICE)
  .where("visibility_mode", "==", mode)
  .where("is_hidden", "==", false)
  .where("is_removed", "==", false)
  .orderBy("timestamp_epoch_ms", "desc")
  .get();

/** The app's exact shape (FirestoreAuthorFartsRepository): id as the tie-break order, a page-2 cursor. */
const appPage = (db: Db, after?: [number, string]) => {
  let query = db.collection("farts")
    .where("author_user_id", "==", ALICE)
    .where("visibility_mode", "in", ["PUBLIC", "FOLLOWERS"])
    .where("is_hidden", "==", false)
    .where("is_removed", "==", false)
    .orderBy("timestamp_epoch_ms", "desc")
    .orderBy("__name__", "desc");
  if (after) query = query.startAfter(...after);
  return query.limit(1).get();
};

describe("farts by author: the app's paged query", () => {
  it("serves an approved follower page by page and denies a non-follower's page 2", async () => {
    const bob = user(env, BOB);
    const first = await assertSucceeds(appPage(bob));
    expect(first.docs.map((d) => d.id)).toEqual(["pub"]);
    const last = first.docs[0];
    const second = await assertSucceeds(appPage(bob, [last.get("timestamp_epoch_ms") as number, last.id]));
    expect(second.docs.map((d) => d.id)).toEqual(["fol"]);
    await assertFails(appPage(user(env, DAVE), [last.get("timestamp_epoch_ms") as number, last.id]));
  });
});

describe("farts by author: single query with visibility_mode in [PUBLIC, FOLLOWERS]", () => {
  it("lets the owner and an approved follower list it, and returns exactly the visible farts", async () => {
    for (const viewer of [ALICE, BOB]) {
      const snap = await assertSucceeds(combined(user(env, viewer)));
      expect(snap.docs.map((d) => d.id), viewer).toEqual(["pub", "fol"]);
    }
  });

  it("denies a pending requester, a non-follower, anonymous and signed-out viewers", async () => {
    await assertFails(combined(user(env, CAROL)));
    await assertFails(combined(user(env, DAVE)));
    await assertFails(combined(anonymous(env)));
    await assertFails(combined(signedOut(env)));
  });

  it("denies an approved follower when blocked either way", async () => {
    await assertFails(combined(user(env, ERIN))); // the author blocked the follower
    await assertFails(combined(user(env, FRED))); // the follower blocked the author
  });
});

describe("farts by author: two queries, one per visibility", () => {
  it("lets anyone signed in list the PUBLIC query, blocked or not (unchanged)", async () => {
    for (const viewer of [BOB, CAROL, DAVE, ERIN, FRED]) {
      const snap = await assertSucceeds(byMode(user(env, viewer), "PUBLIC"));
      expect(snap.docs.map((d) => d.id), viewer).toEqual(["pub"]);
    }
    await assertSucceeds(byMode(anonymous(env), "PUBLIC"));
    await assertFails(byMode(signedOut(env), "PUBLIC"));
  });

  it("lets the owner and an approved follower list the FOLLOWERS query", async () => {
    for (const viewer of [ALICE, BOB]) {
      const snap = await assertSucceeds(byMode(user(env, viewer), "FOLLOWERS"));
      expect(snap.docs.map((d) => d.id), viewer).toEqual(["fol"]);
    }
  });

  it("denies the FOLLOWERS query to a pending requester, a non-follower, blocked followers and signed-out", async () => {
    for (const viewer of [CAROL, DAVE, ERIN, FRED]) await assertFails(byMode(user(env, viewer), "FOLLOWERS"));
    await assertFails(byMode(anonymous(env), "FOLLOWERS"));
    await assertFails(byMode(signedOut(env), "FOLLOWERS"));
  });
});

describe("farts by author: what a follower cannot reach", () => {
  it("denies PRIVATE farts, and queries that don't pin hidden and removed", async () => {
    const bob = user(env, BOB);
    await assertFails(byMode(bob, "PRIVATE"));
    await assertFails(bob.collection("farts").where("author_user_id", "==", ALICE).get());
    await assertFails(bob.collection("farts").where("author_user_id", "==", ALICE)
      .where("visibility_mode", "==", "FOLLOWERS").get());
    await assertFails(bob.collection("farts").where("author_user_id", "==", ALICE)
      .where("visibility_mode", "==", "FOLLOWERS").where("is_hidden", "==", true).where("is_removed", "==", false).get());
    await assertFails(bob.collection("farts").where("author_user_id", "==", ALICE)
      .where("visibility_mode", "in", ["PUBLIC", "FOLLOWERS", "PRIVATE"])
      .where("is_hidden", "==", false).where("is_removed", "==", false).get());
  });

  it("denies following one author and reading another's FOLLOWERS farts", async () => {
    await assertFails(user(env, BOB).collection("farts").where("author_user_id", "==", CAROL)
      .where("visibility_mode", "==", "FOLLOWERS").where("is_hidden", "==", false)
      .where("is_removed", "==", false).get());
  });
});
