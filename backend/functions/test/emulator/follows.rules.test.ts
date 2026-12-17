import { assertFails, assertSucceeds, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import firebase from "firebase/compat/app";
import { afterAll, beforeAll, beforeEach, describe, it } from "vitest";
import { ALICE, BOB, CAROL, anonymous, createEnv, seed, serverNow, signedOut, user, type Data } from "./helpers";

// follow_relationships + follow_declines (ADR-0034, follow-graph decisions 1–8, DataContracts §3.5 / §5.3).
// ALICE and BOB are 18+, TEEN and TEEN2 are 13–17, CAROL is 18+ with an open following list.

const TEEN = "teen";
const TEEN2 = "teen2";

let env: RulesTestEnvironment;

beforeAll(async () => {
  env = await createEnv();
});
afterAll(async () => {
  await env.cleanup();
});

const profile = (uid: string, open = false): Data => ({
  user_id: uid, display_name: uid, avatar_id: "a", follower_count: 0, following_count: 0,
  is_following_list_public: open,
});
const account = (band: string): Data => ({ age_band: band });

beforeEach(async () => {
  await env.clearFirestore();
  await seed(env, {
    [`users/${ALICE}`]: profile(ALICE),
    [`users/${ALICE}/private/account`]: account("AGE_18_PLUS"),
    [`users/${BOB}`]: profile(BOB),
    [`users/${BOB}/private/account`]: account("AGE_18_PLUS"),
    [`users/${CAROL}`]: profile(CAROL, true),
    [`users/${CAROL}/private/account`]: account("AGE_18_PLUS"),
    [`users/${TEEN}`]: profile(TEEN),
    [`users/${TEEN}/private/account`]: account("AGE_13_17"),
    [`users/${TEEN2}`]: profile(TEEN2),
    [`users/${TEEN2}/private/account`]: account("AGE_13_17"),
  });
});

const rel = (from: string, to: string) => `follow_relationships/${from}_${to}`;
const isMinor = (uid: string) => uid.startsWith("teen");
const follow = (from: string, to: string, status: string): Data => ({
  from_user_id: from, to_user_id: to, status, from_minor: isMinor(from), requested_at: serverNow(),
});
const stored = (from: string, to: string, status: string): Data => ({
  from_user_id: from, to_user_id: to, status, from_minor: isMinor(from), requested_at: firebase.firestore.Timestamp.now(),
});

describe("follow create: the age-band model (ADR-0034)", () => {
  it("follows an 18+ user at once, from an adult or a teen, anonymous sessions included", async () => {
    await assertSucceeds(user(env, ALICE).doc(rel(ALICE, BOB)).set(follow(ALICE, BOB, "APPROVED")));
    await assertSucceeds(user(env, TEEN).doc(rel(TEEN, BOB)).set(follow(TEEN, BOB, "APPROVED")));
    await seed(env, { "users/anon-1/private/account": account("AGE_18_PLUS") });
    await assertSucceeds(anonymous(env, "anon-1").doc(rel("anon-1", ALICE)).set(follow("anon-1", ALICE, "APPROVED")));
  });

  it("denies a wrong from_minor flag", async () => {
    await assertFails(user(env, TEEN).doc(rel(TEEN, BOB)).set({ ...follow(TEEN, BOB, "APPROVED"), from_minor: false }));
    await assertFails(user(env, ALICE).doc(rel(ALICE, BOB)).set({ ...follow(ALICE, BOB, "APPROVED"), from_minor: true }));
    const noFlag = follow(ALICE, BOB, "APPROVED");
    delete noFlag.from_minor;
    await assertFails(user(env, ALICE).doc(rel(ALICE, BOB)).set(noFlag));
  });

  it("denies a pending request to an 18+ user (follows are instant there)", async () => {
    await assertFails(user(env, ALICE).doc(rel(ALICE, BOB)).set(follow(ALICE, BOB, "PENDING")));
  });

  it("lets a teen request a teen, only as PENDING", async () => {
    await assertSucceeds(user(env, TEEN).doc(rel(TEEN, TEEN2)).set(follow(TEEN, TEEN2, "PENDING")));
    await env.clearFirestore();
    await seed(env, {
      [`users/${TEEN2}`]: profile(TEEN2),
      [`users/${TEEN2}/private/account`]: account("AGE_13_17"),
      [`users/${TEEN}/private/account`]: account("AGE_13_17"),
    });
    await assertFails(user(env, TEEN).doc(rel(TEEN, TEEN2)).set(follow(TEEN, TEEN2, "APPROVED")));
  });

  it("denies an adult following or requesting a teen", async () => {
    await assertFails(user(env, ALICE).doc(rel(ALICE, TEEN)).set(follow(ALICE, TEEN, "APPROVED")));
    await assertFails(user(env, ALICE).doc(rel(ALICE, TEEN)).set(follow(ALICE, TEEN, "PENDING")));
  });

  it("fails closed when an account doc or the target profile is missing", async () => {
    // No account for the requester: they can't follow anyone, a teen or an adult (they might be 13–17).
    await assertFails(user(env, "nobody").doc(rel("nobody", TEEN)).set(follow("nobody", TEEN, "PENDING")));
    await assertFails(user(env, "nobody").doc(rel("nobody", BOB)).set(follow("nobody", BOB, "APPROVED")));
    // No profile for the target.
    await assertFails(user(env, ALICE).doc(rel(ALICE, "ghost")).set(follow(ALICE, "ghost", "APPROVED")));
    // A profile but no account doc for the target.
    await seed(env, { "users/noband": profile("noband") });
    await assertFails(user(env, ALICE).doc(rel(ALICE, "noband")).set(follow(ALICE, "noband", "APPROVED")));
  });

  it("denies following yourself, as someone else, a mismatched id, extra fields or a client timestamp", async () => {
    await assertFails(user(env, ALICE).doc(rel(ALICE, ALICE)).set(follow(ALICE, ALICE, "APPROVED")));
    await assertFails(user(env, ALICE).doc(rel(BOB, CAROL)).set(follow(BOB, CAROL, "APPROVED")));
    await assertFails(user(env, ALICE).doc(rel(ALICE, CAROL)).set(follow(ALICE, BOB, "APPROVED")));
    await assertFails(user(env, ALICE).doc(rel(ALICE, BOB)).set({ ...follow(ALICE, BOB, "APPROVED"), resolved_at: serverNow() }));
    await assertFails(user(env, ALICE).doc(rel(ALICE, BOB)).set({ ...follow(ALICE, BOB, "APPROVED"), requested_at: firebase.firestore.Timestamp.now() }));
    await assertFails(user(env, ALICE).doc(rel(ALICE, BOB)).set(follow(ALICE, BOB, "BLOCKED")));
  });

  it("denies following across a block in either direction", async () => {
    await seed(env, { [`blocks/${BOB}_${ALICE}`]: { blocker_id: BOB, blocked_id: ALICE } });
    await assertFails(user(env, ALICE).doc(rel(ALICE, BOB)).set(follow(ALICE, BOB, "APPROVED")));
    await seed(env, { [`blocks/${CAROL}_${ALICE}`]: { blocker_id: CAROL, blocked_id: ALICE } });
    await assertFails(user(env, CAROL).doc(rel(CAROL, ALICE)).set(follow(CAROL, ALICE, "APPROVED")));
  });

  it("denies a second request while one exists (the doc id is the pair), and signed-out callers", async () => {
    await seed(env, { [rel(TEEN, TEEN2)]: stored(TEEN, TEEN2, "PENDING") });
    await assertFails(user(env, TEEN).doc(rel(TEEN, TEEN2)).set(follow(TEEN, TEEN2, "PENDING")));
    await assertFails(signedOut(env).doc(rel(ALICE, BOB)).set(follow(ALICE, BOB, "APPROVED")));
  });
});

describe("follow update: only the target approves a pending request", () => {
  const approve = { status: "APPROVED", resolved_at: serverNow() };

  beforeEach(async () => {
    await seed(env, { [rel(TEEN, TEEN2)]: stored(TEEN, TEEN2, "PENDING"), [rel(ALICE, BOB)]: stored(ALICE, BOB, "APPROVED") });
  });

  it("lets the target approve", async () => {
    await assertSucceeds(user(env, TEEN2).doc(rel(TEEN, TEEN2)).update(approve));
  });

  it("denies the requester approving their own request, other users and signed out", async () => {
    await assertFails(user(env, TEEN).doc(rel(TEEN, TEEN2)).update(approve));
    await assertFails(user(env, ALICE).doc(rel(TEEN, TEEN2)).update(approve));
    await assertFails(signedOut(env).doc(rel(TEEN, TEEN2)).update(approve));
  });

  it("denies other changes: back to pending, other fields, a client timestamp, an approved edge", async () => {
    const db = user(env, TEEN2);
    await assertFails(db.doc(rel(TEEN, TEEN2)).update({ status: "REJECTED", resolved_at: serverNow() }));
    await assertFails(db.doc(rel(TEEN, TEEN2)).update({ ...approve, from_user_id: CAROL }));
    await assertFails(db.doc(rel(TEEN, TEEN2)).update({ status: "APPROVED", resolved_at: firebase.firestore.Timestamp.now() }));
    await assertFails(user(env, BOB).doc(rel(ALICE, BOB)).update({ status: "PENDING" }));
  });

  it("denies approving across a block", async () => {
    await seed(env, { [`blocks/${TEEN2}_${TEEN}`]: { blocker_id: TEEN2, blocked_id: TEEN } });
    await assertFails(user(env, TEEN2).doc(rel(TEEN, TEEN2)).update(approve));
  });
});

describe("follow delete: unfollow, cancel, remove follower", () => {
  beforeEach(async () => {
    await seed(env, { [rel(ALICE, BOB)]: stored(ALICE, BOB, "APPROVED"), [rel(TEEN, TEEN2)]: stored(TEEN, TEEN2, "PENDING") });
  });

  it("lets either side delete the edge", async () => {
    await assertSucceeds(user(env, ALICE).doc(rel(ALICE, BOB)).delete());
    await assertSucceeds(user(env, TEEN2).doc(rel(TEEN, TEEN2)).delete());
  });

  it("lets an adult remove an adult follower, never a 13–17 one (which stays anonymous)", async () => {
    await seed(env, { [rel(TEEN, BOB)]: stored(TEEN, BOB, "APPROVED") });
    await assertFails(user(env, BOB).doc(rel(TEEN, BOB)).delete());
    await assertFails(user(env, BOB).doc(rel(TEEN2, BOB)).delete());
    await assertSucceeds(user(env, BOB).doc(rel(ALICE, BOB)).delete());
    await assertSucceeds(user(env, TEEN).doc(rel(TEEN, BOB)).delete());
  });

  it("denies anyone else and signed out", async () => {
    await assertFails(user(env, CAROL).doc(rel(ALICE, BOB)).delete());
    await assertFails(signedOut(env).doc(rel(TEEN, TEEN2)).delete());
  });
});

describe("follow reads: lists stay private unless the following list is opened (ADR-0012)", () => {
  beforeEach(async () => {
    await seed(env, {
      [rel(ALICE, BOB)]: stored(ALICE, BOB, "APPROVED"),
      [rel(CAROL, BOB)]: stored(CAROL, BOB, "APPROVED"),
      [rel(TEEN, TEEN2)]: stored(TEEN, TEEN2, "PENDING"),
    });
  });

  it("lets either side read the edge and query their own lists", async () => {
    await assertSucceeds(user(env, ALICE).doc(rel(ALICE, BOB)).get());
    await assertSucceeds(user(env, BOB).doc(rel(ALICE, BOB)).get());
    await assertSucceeds(user(env, BOB).collection("follow_relationships")
      .where("to_user_id", "==", BOB).where("from_minor", "==", false).get());
    await assertSucceeds(user(env, ALICE).collection("follow_relationships").where("from_user_id", "==", ALICE).get());
    await assertSucceeds(user(env, TEEN2).collection("follow_relationships")
      .where("to_user_id", "==", TEEN2).where("status", "==", "PENDING").get());
  });

  it("lets a requester list the requests they sent (Requested rows), and no one else", async () => {
    const sent = (uid: string) => user(env, uid).collection("follow_relationships")
      .where("from_user_id", "==", TEEN).where("status", "==", "PENDING").get();
    await assertSucceeds(sent(TEEN));
    await assertFails(sent(ALICE));
    await assertFails(signedOut(env).collection("follow_relationships")
      .where("from_user_id", "==", TEEN).where("status", "==", "PENDING").get());
  });

  it("denies a third party a closed following list and anyone's follower list", async () => {
    await assertFails(user(env, CAROL).doc(rel(ALICE, BOB)).get());
    await assertFails(user(env, CAROL).collection("follow_relationships").where("from_user_id", "==", ALICE).get());
    await assertFails(user(env, ALICE).collection("follow_relationships").where("to_user_id", "==", BOB).get());
    await assertFails(user(env, ALICE).collection("follow_relationships").get());
    await assertFails(signedOut(env).doc(rel(ALICE, BOB)).get());
  });

  it("lets anyone read an opened following list's approved edges, not its pending ones", async () => {
    await assertSucceeds(user(env, ALICE).doc(rel(CAROL, BOB)).get());
    await assertSucceeds(user(env, ALICE).collection("follow_relationships")
      .where("from_user_id", "==", CAROL).where("status", "==", "APPROVED").get());
    await assertFails(user(env, ALICE).collection("follow_relationships").where("from_user_id", "==", CAROL).get());
  });

  it("shows a teen's opened following list to teens only, never to adults", async () => {
    await seed(env, {
      [`users/${TEEN}`]: profile(TEEN, true),
      [rel(TEEN, TEEN2)]: stored(TEEN, TEEN2, "APPROVED"),
      "users/teen3/private/account": account("AGE_13_17"),
    });
    const query = (uid: string) => user(env, uid).collection("follow_relationships")
      .where("from_user_id", "==", TEEN).where("status", "==", "APPROVED").get();
    await assertSucceeds(query("teen3"));
    await assertSucceeds(user(env, "teen3").doc(rel(TEEN, TEEN2)).get());
    await assertFails(query(ALICE));
    await assertFails(user(env, ALICE).doc(rel(TEEN, TEEN2)).get());
    // No account doc for the viewer: fails closed.
    await assertFails(query("nobody"));
  });

  it("keeps a teen follower anonymous to the adult they follow; teens still see their teen followers", async () => {
    await seed(env, { [rel(TEEN, BOB)]: stored(TEEN, BOB, "APPROVED"), [rel(TEEN2, TEEN)]: stored(TEEN2, TEEN, "APPROVED") });
    await assertFails(user(env, BOB).doc(rel(TEEN, BOB)).get());
    await assertFails(user(env, BOB).collection("follow_relationships").where("to_user_id", "==", BOB).get());
    await assertSucceeds(user(env, BOB).collection("follow_relationships")
      .where("to_user_id", "==", BOB).where("from_minor", "==", false).get());
    await assertSucceeds(user(env, TEEN).doc(rel(TEEN, BOB)).get());
    await assertSucceeds(user(env, TEEN).doc(rel(TEEN2, TEEN)).get());
    await assertSucceeds(user(env, TEEN).collection("follow_relationships").where("to_user_id", "==", TEEN).get());
  });

  it("hides an opened following list across a block", async () => {
    await seed(env, { [`blocks/${CAROL}_${ALICE}`]: { blocker_id: CAROL, blocked_id: ALICE } });
    await assertFails(user(env, ALICE).doc(rel(CAROL, BOB)).get());
  });
});

describe("follow_declines: the target's silent decline marker", () => {
  const decline = (from: string, to: string, at: unknown = serverNow()): Data => ({
    from_user_id: from, to_user_id: to, declined_at: at,
  });
  const marker = (from: string, to: string) => `follow_declines/${from}_${to}`;

  beforeEach(async () => {
    await seed(env, { [rel(TEEN, TEEN2)]: stored(TEEN, TEEN2, "PENDING"), [rel(ALICE, BOB)]: stored(ALICE, BOB, "APPROVED") });
  });

  it("lets the target decline a pending request", async () => {
    await assertSucceeds(user(env, TEEN2).doc(marker(TEEN, TEEN2)).set(decline(TEEN, TEEN2)));
  });

  it("denies a client timestamp or extra fields", async () => {
    await assertFails(user(env, TEEN2).doc(marker(TEEN, TEEN2)).set(decline(TEEN, TEEN2, firebase.firestore.Timestamp.now())));
    await assertFails(user(env, TEEN2).doc(marker(TEEN, TEEN2)).set({ ...decline(TEEN, TEEN2), expire_at: serverNow() }));
  });

  it("denies the requester, other users, an approved edge, a missing request and signed out", async () => {
    await assertFails(user(env, TEEN).doc(marker(TEEN, TEEN2)).set(decline(TEEN, TEEN2)));
    await assertFails(user(env, ALICE).doc(marker(TEEN, TEEN2)).set(decline(TEEN, TEEN2)));
    await assertFails(user(env, BOB).doc(marker(ALICE, BOB)).set(decline(ALICE, BOB)));
    await assertFails(user(env, TEEN2).doc(marker(CAROL, TEEN2)).set(decline(CAROL, TEEN2)));
    await assertFails(signedOut(env).doc(marker(TEEN, TEEN2)).set(decline(TEEN, TEEN2)));
  });

  it("is readable by the target only, and never updated or deleted by a client", async () => {
    await seed(env, { [marker(TEEN, TEEN2)]: { from_user_id: TEEN, to_user_id: TEEN2, declined_at: 1 } });
    await assertSucceeds(user(env, TEEN2).doc(marker(TEEN, TEEN2)).get());
    await assertSucceeds(user(env, TEEN2).collection("follow_declines").where("to_user_id", "==", TEEN2).get());
    await assertFails(user(env, TEEN).doc(marker(TEEN, TEEN2)).get());
    await assertFails(user(env, TEEN2).doc(marker(TEEN, TEEN2)).delete());
    await assertFails(user(env, TEEN2).doc(marker(TEEN, TEEN2)).update({ declined_at: 3 }));
  });
});

describe("users/{uid}/friend_farts: the owner's Friends list (follow-graph decision 11)", () => {
  beforeEach(async () => {
    await seed(env, { [`users/${BOB}/friend_farts/f1`]: { fart_id: "f1", author_user_id: ALICE } });
  });

  it("is readable by its owner only, list included", async () => {
    await assertSucceeds(user(env, BOB).doc(`users/${BOB}/friend_farts/f1`).get());
    await assertSucceeds(user(env, BOB).collection(`users/${BOB}/friend_farts`).get());
    await assertFails(user(env, ALICE).doc(`users/${BOB}/friend_farts/f1`).get());
    await assertFails(user(env, ALICE).collection(`users/${BOB}/friend_farts`).get());
    await assertFails(anonymous(env, "anon-1").collection(`users/${BOB}/friend_farts`).get());
    await assertFails(signedOut(env).doc(`users/${BOB}/friend_farts/f1`).get());
  });

  it("is never written by a client, not even its owner", async () => {
    await assertFails(user(env, BOB).doc(`users/${BOB}/friend_farts/f2`).set({ fart_id: "f2", author_user_id: ALICE }));
    await assertFails(user(env, BOB).doc(`users/${BOB}/friend_farts/f1`).update({ description_text: "x" }));
    await assertFails(user(env, BOB).doc(`users/${BOB}/friend_farts/f1`).delete());
  });
});
