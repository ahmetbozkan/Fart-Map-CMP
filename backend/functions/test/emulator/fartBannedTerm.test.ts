import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, type Firestore } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { afterAll, beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import { OFFICIAL_AUTHOR_ID } from "../../src/lib/official";
import { handleFartBannedTerm, resetBannedTermsCache } from "../../src/triggers/fartBannedTerm";

// Admin SDK against the Firestore emulator (FIRESTORE_EMULATOR_HOST is set by `firebase emulators:exec`).
let app: App;
let db: Firestore;

beforeAll(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
  app = initializeApp({ projectId: "demo-fartmap" }, "fart-banned-term-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});
beforeEach(async () => {
  for (const collection of ["function_runs", "farts", "moderation_reports", "app_config"]) {
    await db.recursiveDelete(db.collection(collection));
  }
  resetBannedTermsCache();
  vi.restoreAllMocks();
});

const DIRTY = "you are a c.u.n.t";
const CLEAN = "Silent but deadly in the elevator";

async function seedFart(fartId: string, overrides: Record<string, unknown> = {}) {
  const data = {
    author_user_id: "alice", visibility_mode: "PUBLIC", description_text: CLEAN, report_count: 0,
    is_hidden: false, is_removed: false, ...overrides,
  };
  await db.doc(`farts/${fartId}`).set(data);
  return data;
}

const fart = async (fartId: string) => (await db.doc(`farts/${fartId}`).get()).data();
const reportDoc = async (fartId: string) => (await db.doc(`moderation_reports/system_banned_term_${fartId}`).get()).data();

describe("onFartBannedTerm: created farts", () => {
  it("hides a fart whose story matches, sets hidden_reason and files one system report", async () => {
    const after = await seedFart("f1", { description_text: DIRTY });
    expect(await handleFartBannedTerm(db, "evt-1", "f1", undefined, after)).toBe("hidden");

    expect(await fart("f1")).toMatchObject({ is_hidden: true, hidden_reason: "BANNED_TERM" });
    expect(await reportDoc("f1")).toMatchObject({
      report_id: "system_banned_term_f1", reporter_user_id: "system", target_type: "FART", target_id: "f1",
      reason_code: "BANNED_TERM", status: "OPEN",
    });
    expect(JSON.stringify(await reportDoc("f1"))).not.toContain("cunt");
  });

  it("leaves a clean story untouched and files nothing", async () => {
    const after = await seedFart("f2");
    expect(await handleFartBannedTerm(db, "evt-2", "f2", undefined, after)).toBe("clean");
    expect(await fart("f2")).toMatchObject({ is_hidden: false });
    expect((await fart("f2"))?.hidden_reason).toBeUndefined();
    expect(await reportDoc("f2")).toBeUndefined();
  });

  it("ignores a fart without a story", async () => {
    const after = await seedFart("f3", { description_text: null });
    expect(await handleFartBannedTerm(db, "evt-3", "f3", undefined, after)).toBe("clean");
  });

  it("is idempotent: a redelivery changes nothing", async () => {
    const after = await seedFart("f4", { description_text: DIRTY });
    expect(await handleFartBannedTerm(db, "evt-dup", "f4", undefined, after)).toBe("hidden");
    const first = await reportDoc("f4");
    expect(await handleFartBannedTerm(db, "evt-dup", "f4", undefined, after)).toBe("skipped_duplicate");
    expect(await reportDoc("f4")).toEqual(first);
  });

  it("creates the report only if absent: a second event keeps the first report", async () => {
    const after = await seedFart("f5", { description_text: DIRTY });
    await handleFartBannedTerm(db, "evt-a", "f5", undefined, after);
    const first = await reportDoc("f5");
    await db.doc("moderation_reports/system_banned_term_f5").update({ status: "REVIEWED" });
    expect(await handleFartBannedTerm(db, "evt-b", "f5", { description_text: CLEAN }, after)).toBe("hidden");
    expect(await reportDoc("f5")).toMatchObject({ status: "REVIEWED", created_at: first?.created_at });
  });
});

describe("onFartBannedTerm: story edits", () => {
  it("hides a fart whose edit adds a term", async () => {
    const before = await seedFart("e1");
    const after = { ...before, description_text: "now with a rapist twist" };
    await db.doc("farts/e1").update({ description_text: after.description_text });
    expect(await handleFartBannedTerm(db, "evt-e1", "e1", before, after)).toBe("hidden");
    expect(await fart("e1")).toMatchObject({ is_hidden: true, hidden_reason: "BANNED_TERM" });
  });

  it("ignores writes that don't touch the story", async () => {
    const before = await seedFart("e2", { description_text: DIRTY });
    const after = { ...before, visibility_mode: "PRIVATE" };
    expect(await handleFartBannedTerm(db, "evt-e2", "e2", before, after)).toBe("skipped_event");
    expect(await fart("e2")).toMatchObject({ is_hidden: false });
  });

  it("does not un-hide when a later edit removes the term", async () => {
    const dirty = await seedFart("e3", { description_text: DIRTY });
    await handleFartBannedTerm(db, "evt-e3a", "e3", undefined, dirty);
    const cleaned = { ...dirty, description_text: CLEAN };
    await db.doc("farts/e3").update({ description_text: CLEAN });
    expect(await handleFartBannedTerm(db, "evt-e3b", "e3", dirty, cleaned)).toBe("clean");
    expect(await fart("e3")).toMatchObject({ is_hidden: true, hidden_reason: "BANNED_TERM" });
  });

  it("ignores a deleted fart document", async () => {
    expect(await handleFartBannedTerm(db, "evt-del", "gone", { description_text: DIRTY }, undefined)).toBe("skipped_event");
  });
});

describe("onFartBannedTerm: visibility (PRIVATE is never hidden or reported)", () => {
  it("leaves a PRIVATE fart with a banned term untouched, on create and on edit", async () => {
    const created = await seedFart("p1", { description_text: DIRTY, visibility_mode: "PRIVATE" });
    expect(await handleFartBannedTerm(db, "evt-p1", "p1", undefined, created)).toBe("skipped_private");
    const before = await seedFart("p2", { visibility_mode: "PRIVATE" });
    const after = { ...before, description_text: DIRTY };
    await db.doc("farts/p2").update({ description_text: DIRTY });
    expect(await handleFartBannedTerm(db, "evt-p2", "p2", before, after)).toBe("skipped_private");
    for (const id of ["p1", "p2"]) {
      expect(await fart(id)).toMatchObject({ is_hidden: false });
      expect(await reportDoc(id)).toBeUndefined();
    }
  });

  it("treats an unknown visibility as private", async () => {
    const after = await seedFart("p3", { description_text: DIRTY, visibility_mode: "WEIRD" });
    expect(await handleFartBannedTerm(db, "evt-p3", "p3", undefined, after)).toBe("skipped_private");
  });

  it("checks FOLLOWERS farts on create", async () => {
    const after = await seedFart("p4", { description_text: DIRTY, visibility_mode: "FOLLOWERS" });
    expect(await handleFartBannedTerm(db, "evt-p4", "p4", undefined, after)).toBe("hidden");
  });

  it("checks the stored story when a PRIVATE fart becomes shared", async () => {
    const before = await seedFart("p5", { description_text: DIRTY, visibility_mode: "PRIVATE" });
    const after = { ...before, visibility_mode: "PUBLIC" };
    await db.doc("farts/p5").update({ visibility_mode: "PUBLIC" });
    expect(await handleFartBannedTerm(db, "evt-p5", "p5", before, after)).toBe("hidden");
    expect(await fart("p5")).toMatchObject({ is_hidden: true, hidden_reason: "BANNED_TERM" });
    expect(await reportDoc("p5")).toBeDefined();
  });

  it("does not recheck a shared fart whose visibility changes between shared modes", async () => {
    const before = await seedFart("p6", { description_text: DIRTY });
    const after = { ...before, visibility_mode: "FOLLOWERS" };
    expect(await handleFartBannedTerm(db, "evt-p6", "p6", before, after)).toBe("skipped_event");
  });

  it("re-checks the stored visibility: a fart made PRIVATE since the event is left alone", async () => {
    const after = await seedFart("p7", { description_text: DIRTY });
    await db.doc("farts/p7").update({ visibility_mode: "PRIVATE" });
    expect(await handleFartBannedTerm(db, "evt-p7", "p7", undefined, after)).toBe("skipped_private");
    expect(await reportDoc("p7")).toBeUndefined();
    expect(await fart("p7")).toMatchObject({ is_hidden: false });
  });
});

describe("onFartBannedTerm: skipped farts", () => {
  it("skips a removed fart", async () => {
    const after = await seedFart("r1", { description_text: DIRTY, is_removed: true, removed_reason: "USER_DELETED" });
    expect(await handleFartBannedTerm(db, "evt-r1", "r1", undefined, after)).toBe("skipped_removed");
    expect(await fart("r1")).toMatchObject({ is_hidden: false });
    expect(await reportDoc("r1")).toBeUndefined();
  });

  it("skips an official landmark marker", async () => {
    const after = await seedFart("official_x", { description_text: DIRTY, author_user_id: OFFICIAL_AUTHOR_ID, is_official: true });
    expect(await handleFartBannedTerm(db, "evt-o1", "official_x", undefined, after)).toBe("skipped_official");
    expect(await fart("official_x")).toMatchObject({ is_hidden: false });
  });

  it("skips a fart removed between the event and the check", async () => {
    const after = await seedFart("r2", { description_text: DIRTY });
    await db.doc("farts/r2").update({ is_removed: true });
    expect(await handleFartBannedTerm(db, "evt-r2", "r2", undefined, after)).toBe("skipped_removed");
    expect(await reportDoc("r2")).toBeUndefined();
  });
});

describe("onFartBannedTerm: the list", () => {
  it("uses app_config/banned_terms when present (editable without a release)", async () => {
    await db.doc("app_config/banned_terms").set({ version: 2, terms: ["gassy gus"] });
    const hit = await seedFart("l1", { description_text: "Hello Gassy Gus" });
    expect(await handleFartBannedTerm(db, "evt-l1", "l1", undefined, hit)).toBe("hidden");
    // The bundled list is not consulted when the doc exists.
    const other = await seedFart("l2", { description_text: DIRTY });
    expect(await handleFartBannedTerm(db, "evt-l2", "l2", undefined, other)).toBe("clean");
  });

  it("falls back to the bundled list when the doc is missing", async () => {
    const after = await seedFart("l3", { description_text: DIRTY });
    expect(await handleFartBannedTerm(db, "evt-l3", "l3", undefined, after)).toBe("hidden");
  });

  it("ends without throwing when neither the doc nor the bundled list loads", async () => {
    const calls: unknown[][] = [];
    vi.spyOn(logger, "error").mockImplementation((...args: unknown[]) => {
      calls.push(args);
    });
    const after = await seedFart("u1", { description_text: DIRTY, author_user_id: "author-secret-uid" });
    const broken = () => {
      throw new Error("boom: cunt");
    };
    expect(await handleFartBannedTerm(db, "evt-u1", "u1", undefined, after, Date.now(), broken))
      .toBe("skipped_unavailable");
    expect(await fart("u1")).toMatchObject({ is_hidden: false });
    expect(await reportDoc("u1")).toBeUndefined();
    const logged = JSON.stringify(calls);
    expect(logged).toContain("banned_terms_unavailable");
    expect(logged).toContain("u1");
    expect(logged).not.toContain("author-secret-uid");
    expect(logged).not.toContain("cunt");
    // Done, not retried: the same event is a duplicate afterwards.
    expect(await handleFartBannedTerm(db, "evt-u1", "u1", undefined, after, Date.now(), broken)).toBe("skipped_duplicate");
  });

  it("caches the list per instance for a short time", async () => {
    await db.doc("app_config/banned_terms").set({ version: 1, terms: ["alpha beta"] });
    const first = await seedFart("c1", { description_text: "alpha beta" });
    expect(await handleFartBannedTerm(db, "evt-c1", "c1", undefined, first, 1_000)).toBe("hidden");
    await db.doc("app_config/banned_terms").set({ version: 2, terms: ["gamma delta"] });
    const second = await seedFart("c2", { description_text: "alpha beta" });
    expect(await handleFartBannedTerm(db, "evt-c2", "c2", undefined, second, 2_000)).toBe("hidden");
    const third = await seedFart("c3", { description_text: "alpha beta" });
    expect(await handleFartBannedTerm(db, "evt-c3", "c3", undefined, third, 1_000 + 10 * 60_000)).toBe("clean");
  });
});

describe("onFartBannedTerm: logs", () => {
  it("logs the fart id and outcome, never the story, the term or the author", async () => {
    const after = await seedFart("g1", { description_text: DIRTY, author_user_id: "author-secret-uid" });
    const calls: unknown[][] = [];
    for (const level of ["info", "warn", "error"] as const) {
      vi.spyOn(logger, level).mockImplementation((...args: unknown[]) => {
        calls.push([level, ...args]);
      });
    }
    await handleFartBannedTerm(db, "evt-g1", "g1", undefined, after);
    const logged = JSON.stringify(calls);
    expect(logged).toContain("g1");
    expect(logged).not.toContain("author-secret-uid");
    expect(logged).not.toContain("c.u.n.t");
    expect(logged).not.toContain("cunt");
  });
});
