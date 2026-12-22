import { generateKeyPairSync, sign } from "node:crypto";
import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, Timestamp, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { tokenIdFor } from "../../src/lib/rewardedAds";
import { handleFartCreated } from "../../src/triggers/fartCreated";
import { handleFartRemoved } from "../../src/triggers/fartRemoved";
import { handleRewardCallback, type RewardCallbackDeps } from "../../src/webhooks/admobRewardCallback";

// admobRewardCallback and token consumption against the Firestore emulator (monetization-plumbing chunk 3), signed
// with a test key in place of Google's.

let app: App;
let db: Firestore;

const { privateKey, publicKey } = generateKeyPairSync("ec", { namedCurve: "P-256" });
const PEM = publicKey.export({ type: "spki", format: "pem" }).toString();
const NOW = Date.UTC(2026, 11, 22, 12);
const HOUR = 60 * 60 * 1000;
const UNIT = "2747237135";

const deps = (overrides: Partial<RewardCallbackDeps> = {}): RewardCallbackDeps => ({
  db,
  verifierKey: async (id) => (id === "42" ? PEM : null),
  adUnits: new Set([UNIT]),
  dailyCap: async () => 3,
  now: () => NOW,
  ...overrides,
});

interface Fields { tx?: string; user?: string | null; item?: string | null; unit?: string; at?: number }

function query({ tx = "t1", user = "alice", item = "avatar_paid", unit = UNIT, at = NOW }: Fields = {}): string {
  const content = [
    "ad_network=1", `ad_unit=${unit}`, item === null ? null : `custom_data=${item}`, "reward_amount=1",
    "reward_item=unlock", `timestamp=${at}`, `transaction_id=${tx}`, user === null ? null : `user_id=${user}`,
  ].filter((part) => part !== null).join("&");
  return `${content}&signature=${sign("sha256", Buffer.from(content), privateKey).toString("base64url")}&key_id=42`;
}

const call = (fields: Fields = {}, overrides: Partial<RewardCallbackDeps> = {}) =>
  handleRewardCallback({ method: "GET", rawQuery: query(fields) }, deps(overrides));
const tokens = async (uid = "alice") => (await db.collection(`rewarded_unlocks/${uid}/tokens`).get()).docs;

beforeAll(() => {
  app = initializeApp({ projectId: "demo-fartmap" }, "rewarded-ads-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});
beforeEach(async () => {
  for (const name of ["rewarded_unlocks", "users", "cosmetic_items", "farts", "function_runs"]) {
    await db.recursiveDelete(db.collection(name));
  }
  await db.doc("users/alice").set({ user_id: "alice" });
  const item = { is_free: false, is_active: true, rewarded_unlockable: true };
  await db.doc("cosmetic_items/avatar_paid").set({ ...item, type: "AVATAR" });
  await db.doc("cosmetic_items/sound_paid").set({ ...item, type: "SOUND" });
  await db.doc("cosmetic_items/avatar_buy_only").set({ ...item, type: "AVATAR", rewarded_unlockable: false });
  await db.doc("cosmetic_items/avatar_retired").set({ ...item, type: "AVATAR", is_active: false });
  await db.doc("cosmetic_items/marker_theme").set({ ...item, type: "MARKER_THEME" });
});

describe("admobRewardCallback: refusals", () => {
  it("refuses non-GET, malformed and unsigned requests, and writes nothing", async () => {
    expect((await handleRewardCallback({ method: "POST", rawQuery: query() }, deps())).status).toBe(405);
    expect((await handleRewardCallback({ method: "GET", rawQuery: "" }, deps())).status).toBe(400);
    expect((await handleRewardCallback({ method: "GET", rawQuery: query().replace("alice", "bob") }, deps())).status).toBe(403);
    expect((await handleRewardCallback({ method: "GET", rawQuery: query().replace("key_id=42", "key_id=43") }, deps())).status).toBe(403);
    expect(await tokens()).toHaveLength(0);
  });

  it("acknowledges but ignores a foreign ad unit, an old callback, and a missing user or item (Verify URL)", async () => {
    for (const fields of [{ unit: "999" }, { at: NOW - 2 * HOUR }, { user: null }, { item: null }] satisfies Fields[]) {
      expect(await call(fields)).toEqual({ status: 200, body: { status: "ignored" } });
    }
    expect((await call({}, { adUnits: new Set() })).body).toEqual({ status: "ignored" });
    expect(await tokens()).toHaveLength(0);
  });

  it("issues nothing for items ads may not unlock, or for a uid without a profile", async () => {
    for (const item of ["avatar_buy_only", "avatar_retired", "marker_theme", "unknown"]) {
      expect((await call({ item, tx: item })).body, item).toEqual({ status: "not_unlockable" });
    }
    expect((await call({ user: "ghost" })).body).toEqual({ status: "no_profile" });
    expect(await tokens()).toHaveLength(0);
    expect(await tokens("ghost")).toHaveLength(0);
  });

  it("answers 500 when the keys can't be fetched, so Google retries", async () => {
    const down = async () => Promise.reject(Object.assign(new Error("down"), { code: "admob_keys_http_503" }));
    expect((await call({}, { verifierKey: down })).status).toBe(500);
    expect((await call()).body).toEqual({ status: "issued" });
  });
});

describe("admobRewardCallback: tokens and cap", () => {
  it("issues one token for the item, valid for 24 hours, once per ad", async () => {
    expect((await call()).body).toEqual({ status: "issued" });
    expect((await call()).body).toEqual({ status: "duplicate" });
    const docs = await tokens();
    expect(docs.map((doc) => doc.id)).toEqual([tokenIdFor("t1")]);
    expect(docs[0].data()).toEqual({
      token_id: tokenIdFor("t1"),
      item_id: "avatar_paid",
      issued_at: Timestamp.fromMillis(NOW),
      expires_at: Timestamp.fromMillis(NOW + 24 * HOUR),
      consumed_by_fart_id: null,
    });
  });

  it("caps at 3 in a rolling 24 hours, used tokens included; a slot frees up 24 hours after its ad", async () => {
    const at = (hours: number) => ({ now: () => NOW + hours * HOUR });
    for (const [i, hours] of [0, 5, 10].entries()) {
      expect((await call({ tx: `t${i}`, at: NOW + hours * HOUR }, at(hours))).body).toEqual({ status: "issued" });
    }
    await db.doc(`rewarded_unlocks/alice/tokens/${tokenIdFor("t0")}`).update({ consumed_by_fart_id: "f1" });
    expect((await call({ tx: "t4", at: NOW + 23 * HOUR }, at(23))).body).toEqual({ status: "capped" });
    expect((await call({ tx: "t5", at: NOW + 24 * HOUR }, at(24))).body).toEqual({ status: "issued" });
    expect((await call({ tx: "t6", at: NOW + 25 * HOUR }, at(25))).body).toEqual({ status: "capped" });
  });

  it("holds the cap when callbacks arrive together", async () => {
    const results = await Promise.all(["a", "b", "c", "d", "e"].map((tx) => call({ tx })));
    // A callback that loses the transaction race may answer 500 (Google retries it); none may exceed the cap.
    const issued = results.filter((result) => result.body.status === "issued").length;
    expect(issued).toBeGreaterThanOrEqual(1);
    expect(issued).toBeLessThanOrEqual(3);
    expect(await tokens()).toHaveLength(issued);
  }, 60_000);

  it("uses the configured cap; 0 switches rewards off", async () => {
    expect((await call({}, { dailyCap: async () => 0 })).body).toEqual({ status: "capped" });
  });
});

describe("token consumption", () => {
  const ITEMS = { avatar_id: "avatar_paid", sound_id: "sound_paid" };
  const seedFart = async (fartId: string, location: Record<string, unknown>, items: Record<string, unknown> = {}) => {
    await db.doc(`farts/${fartId}`).set({ fart_id: fartId, author_user_id: "alice", is_removed: false, ...ITEMS, ...items });
    await db.doc(`farts/${fartId}/private/location`).set({ lat: 41, lng: 29, ...location });
  };
  const usedBy = async (tokenId: string) =>
    (await db.doc(`rewarded_unlocks/alice/tokens/${tokenId}`).get()).get("consumed_by_fart_id");

  beforeEach(async () => {
    for (const [id, item] of [["tokA", "avatar_paid"], ["tokS", "sound_paid"]]) {
      await db.doc(`rewarded_unlocks/alice/tokens/${id}`).set({ token_id: id, item_id: item, consumed_by_fart_id: null });
    }
  });

  it("onFartCreated uses up the avatar and the sound token, and a later fart doesn't take them over", async () => {
    await seedFart("f1", { avatar_unlock_token_id: "tokA", sound_unlock_token_id: "tokS" });
    await handleFartCreated(db, "e1", "f1");
    expect([await usedBy("tokA"), await usedBy("tokS")]).toEqual(["f1", "f1"]);
    await seedFart("f2", { avatar_unlock_token_id: "tokA" });
    await handleFartCreated(db, "e2", "f2");
    expect(await usedBy("tokA")).toBe("f1");
  });

  it("leaves tokens alone for a fart that names none, or one that doesn't exist", async () => {
    await seedFart("f1", {});
    await handleFartCreated(db, "e1", "f1");
    await seedFart("f2", { avatar_unlock_token_id: "gone" });
    expect(await handleFartCreated(db, "e2", "f2")).toBe("ran");
    expect(await usedBy("tokA")).toBeNull();
  });

  it("doesn't spend a token whose item the fart doesn't carry (sound cleared after the ad)", async () => {
    await seedFart("f1", { sound_unlock_token_id: "tokS" }, { sound_id: null });
    await handleFartCreated(db, "e1", "f1");
    await seedFart("f2", { sound_unlock_token_id: "tokA" });
    await handleFartCreated(db, "e2", "f2");
    expect([await usedBy("tokA"), await usedBy("tokS")]).toEqual([null, null]);
  });

  it("uses the token up even when a dead instance still holds the event's claim", async () => {
    await seedFart("f1", { avatar_unlock_token_id: "tokA" });
    await db.doc("function_runs/onFartCreated:e1").set({ status: "running", lease_until: Timestamp.fromMillis(Date.now() + HOUR) });
    expect(await handleFartCreated(db, "e1", "f1")).toBe("skipped");
    expect(await usedBy("tokA")).toBe("f1");
  });

  it("onFartRemoved uses the token up before purging the location", async () => {
    await seedFart("f1", { sound_unlock_token_id: "tokS" });
    await handleFartRemoved(db, "e1", "f1", { is_removed: false }, { is_removed: true, author_user_id: "alice", ...ITEMS });
    expect(await usedBy("tokS")).toBe("f1");
    expect((await db.doc("farts/f1/private/location").get()).exists).toBe(false);
  });
});
