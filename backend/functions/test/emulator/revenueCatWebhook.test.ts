import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, Timestamp, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { ALL_ACCESS_ENTITLEMENT, type RcSubscriber } from "../../src/lib/revenueCat";
import {
  handleRevenueCatWebhook,
  type RevenueCatDeps,
  type WebhookRequest,
} from "../../src/webhooks/revenueCatWebhook";

// revenueCatWebhook against the Firestore emulator (monetization-plumbing chunk 2). The RevenueCat REST call is
// faked: each test sets what RevenueCat "currently" holds per uid.

let app: App;
let db: Firestore;

const AUTH = "Bearer test-webhook-secret";
const NOW = Date.UTC(2026, 11, 21, 12);
const DAY = 24 * 60 * 60 * 1000;
const COLLECTIONS = ["user_entitlements", "users", "cosmetic_items", "cosmetic_packs", "function_runs"];

let subscribers: Record<string, RcSubscriber | null>;
let fetchCalls: string[];
let failNextFetch: boolean;

const deps = (overrides: Partial<RevenueCatDeps> = {}): RevenueCatDeps => ({
  db,
  expectedAuthorization: AUTH,
  fetchSubscriber: async (uid) => {
    fetchCalls.push(uid);
    if (failNextFetch) {
      failNextFetch = false;
      throw Object.assign(new Error("boom"), { code: "rc_http_503" });
    }
    return subscribers[uid] ?? null;
  },
  acceptSandbox: false,
  now: () => NOW,
  ...overrides,
});

const post = (event: Record<string, unknown>, authorization: string | undefined = AUTH): WebhookRequest => ({
  method: "POST", authorization, body: { api_version: "1.0", event },
});

const purchase = (productId: string, atMs = NOW - DAY): RcSubscriber["non_subscriptions"] => ({
  [productId]: [{ purchase_date: new Date(atMs).toISOString(), is_sandbox: false }],
});
const premium = (expiresMs: number): RcSubscriber => ({
  entitlements: { [ALL_ACCESS_ENTITLEMENT]: { expires_date: new Date(expiresMs).toISOString(), product_identifier: "plus:monthly" } },
  subscriptions: { "plus:monthly": { is_sandbox: false } },
});

async function clear(): Promise<void> {
  for (const name of COLLECTIONS) await db.recursiveDelete(db.collection(name));
}

beforeAll(() => {
  app = initializeApp({ projectId: "demo-fartmap" }, "revenuecat-webhook-test");
  db = getFirestore(app);
});
afterAll(async () => {
  await deleteApp(app);
});
beforeEach(async () => {
  await clear();
  subscribers = {};
  fetchCalls = [];
  failNextFetch = false;
  await db.doc("cosmetic_items/sound_foghorn").set({ item_id: "sound_foghorn", type: "SOUND", is_free: false, is_active: true });
  await db.doc("cosmetic_items/avatar_gas_monarch").set({ item_id: "avatar_gas_monarch", type: "AVATAR", is_free: false, is_active: true });
  for (const uid of ["u1", "old", "new"]) await db.doc(`users/${uid}`).set({ user_id: uid, display_name: "Sneaky Bean 42" });
  await db.doc("cosmetic_packs/pack_royal_court").set({ pack_id: "pack_royal_court", item_ids: ["avatar_gas_monarch", "sound_trumpet_solo"] });
});

describe("revenueCatWebhook: requests it refuses", () => {
  it("refuses non-POST, a missing or wrong Authorization header, and an unconfigured secret", async () => {
    expect((await handleRevenueCatWebhook({ ...post({ id: "e1", type: "RENEWAL", app_user_id: "u1" }), method: "GET" }, deps())).status).toBe(405);
    // An explicit undefined would pick up post()'s default header, so the missing header is set on the request.
    expect((await handleRevenueCatWebhook({ ...post({ id: "e1", type: "RENEWAL", app_user_id: "u1" }), authorization: undefined }, deps())).status).toBe(401);
    expect((await handleRevenueCatWebhook(post({ id: "e1", type: "RENEWAL", app_user_id: "u1" }, "Bearer wrong"), deps())).status).toBe(401);
    expect((await handleRevenueCatWebhook(post({ id: "e1", type: "RENEWAL", app_user_id: "u1" }, AUTH + "x"), deps())).status).toBe(401);
    expect((await handleRevenueCatWebhook(post({ id: "e1", type: "RENEWAL", app_user_id: "u1" }), deps({ expectedAuthorization: "" }))).status).toBe(503);
    expect(fetchCalls).toEqual([]);
    expect((await db.collection("user_entitlements").get()).empty).toBe(true);
  });

  it("rejects a malformed body", async () => {
    const result = await handleRevenueCatWebhook({ method: "POST", authorization: AUTH, body: { event: { type: "RENEWAL" } } }, deps());
    expect(result.status).toBe(400);
  });

  it("acknowledges TEST events and RevenueCat-anonymous users without writing", async () => {
    expect((await handleRevenueCatWebhook(post({ id: "t", type: "TEST", app_user_id: "u1" }), deps())).body).toEqual({ status: "ok" });
    const anon = await handleRevenueCatWebhook(post({ id: "e2", type: "INITIAL_PURCHASE", app_user_id: "$RCAnonymousID:abc" }), deps());
    expect(anon).toEqual({ status: 200, body: { status: "ignored" } });
    expect(fetchCalls).toEqual([]);
  });
});

describe("revenueCatWebhook: mirroring", () => {
  it("mirrors a purchase and a pack from RevenueCat's current state, not the event body", async () => {
    subscribers.u1 = { non_subscriptions: { ...purchase("sound_foghorn"), ...purchase("pack_royal_court", NOW - 2 * DAY) } };
    const result = await handleRevenueCatWebhook(
      post({ id: "e1", type: "NON_RENEWING_PURCHASE", app_user_id: "u1", product_id: "something_else" }),
      deps(),
    );
    expect(result).toEqual({ status: 200, body: { status: "ran" } });

    const doc = (await db.doc("user_entitlements/u1").get()).data();
    expect(doc?.user_id).toBe("u1");
    expect(doc?.premium_active).toBe(false);
    expect(doc?.premium_expires_at).toBeNull();
    expect(Object.keys(doc?.items).sort()).toEqual(["avatar_gas_monarch", "sound_foghorn", "sound_trumpet_solo"]);
    expect(doc?.items.sound_foghorn.source).toBe("PURCHASE");
    expect((doc?.items.avatar_gas_monarch.granted_at as Timestamp).toMillis()).toBe(NOW - 2 * DAY);
    expect(doc?.updated_at).toBeInstanceOf(Timestamp);
  });

  it("runs once per event id: a redelivery doesn't call RevenueCat again", async () => {
    subscribers.u1 = { non_subscriptions: purchase("sound_foghorn") };
    const event = { id: "e1", type: "NON_RENEWING_PURCHASE", app_user_id: "u1" };
    await handleRevenueCatWebhook(post(event), deps());
    const again = await handleRevenueCatWebhook(post(event), deps());
    expect(again).toEqual({ status: 200, body: { status: "skipped" } });
    expect(fetchCalls).toEqual(["u1"]);
  });

  it("answers 500 when RevenueCat fails, and the retry of the same event succeeds", async () => {
    subscribers.u1 = { non_subscriptions: purchase("sound_foghorn") };
    failNextFetch = true;
    const event = { id: "e1", type: "NON_RENEWING_PURCHASE", app_user_id: "u1" };
    expect((await handleRevenueCatWebhook(post(event), deps())).status).toBe(500);
    expect((await db.doc("user_entitlements/u1").get()).exists).toBe(false);

    expect((await handleRevenueCatWebhook(post(event), deps())).body).toEqual({ status: "ran" });
    expect((await db.doc("user_entitlements/u1").get()).data()?.items).toHaveProperty("sound_foghorn");
  });

  it("a refund (purchase gone from RevenueCat) re-locks the item; other sources stay", async () => {
    await db.doc("user_entitlements/u1").set({
      user_id: "u1",
      items: {
        sound_foghorn: { source: "PURCHASE", granted_at: Timestamp.fromMillis(NOW - DAY) },
        avatar_earned: { source: "EARNED", granted_at: Timestamp.fromMillis(NOW - DAY) },
      },
      premium_active: false,
    });
    subscribers.u1 = { non_subscriptions: {} };
    await handleRevenueCatWebhook(post({ id: "e9", type: "CANCELLATION", app_user_id: "u1" }), deps());
    expect(Object.keys((await db.doc("user_entitlements/u1").get()).data()?.items)).toEqual(["avatar_earned"]);
  });

  it("a transfer (restore on another account) re-syncs both accounts", async () => {
    await db.doc("user_entitlements/old").set({
      user_id: "old", items: { sound_foghorn: { source: "PURCHASE", granted_at: Timestamp.fromMillis(NOW - DAY) } },
      premium_active: false,
    });
    subscribers.old = { non_subscriptions: {} };
    subscribers.new = { non_subscriptions: purchase("sound_foghorn") };
    await handleRevenueCatWebhook(
      post({ id: "e3", type: "TRANSFER", transferred_from: ["old"], transferred_to: ["new"] }),
      deps(),
    );
    expect((await db.doc("user_entitlements/old").get()).data()?.items).toEqual({});
    expect((await db.doc("user_entitlements/new").get()).data()?.items).toHaveProperty("sound_foghorn");
  });
});

describe("revenueCatWebhook: robustness", () => {
  it("a write from an older fetch never overwrites a newer sync", async () => {
    await db.doc("user_entitlements/u1").set({
      user_id: "u1", items: {}, premium_active: true,
      premium_expires_at: Timestamp.fromMillis(NOW + DAY), rc_synced_at: Timestamp.fromMillis(NOW + 1000),
    });
    subscribers.u1 = { non_subscriptions: purchase("sound_foghorn") };
    await handleRevenueCatWebhook(post({ id: "late", type: "NON_RENEWING_PURCHASE", app_user_id: "u1" }), deps());
    const doc = (await db.doc("user_entitlements/u1").get()).data();
    expect(doc?.items).toEqual({});
    expect(doc?.premium_active).toBe(true);
  });

  it("writes a kept non-purchase grant back exactly as stored", async () => {
    const expiresAt = Timestamp.fromMillis(NOW + DAY);
    await db.doc("user_entitlements/u1").set({
      user_id: "u1",
      items: { avatar_trial: { source: "REWARDED_AD", granted_at: Timestamp.fromMillis(NOW - DAY), expires_at: expiresAt } },
      premium_active: false,
    });
    subscribers.u1 = { non_subscriptions: {} };
    await handleRevenueCatWebhook(post({ id: "e1", type: "RENEWAL", app_user_id: "u1" }), deps());
    const item = (await db.doc("user_entitlements/u1").get()).data()?.items.avatar_trial;
    expect(item.source).toBe("REWARDED_AD");
    expect((item.expires_at as Timestamp).toMillis()).toBe(expiresAt.toMillis());
  });

  it("ignores ids that are not Firebase uids, and still syncs the real uid in the same event", async () => {
    subscribers.new = { non_subscriptions: purchase("sound_foghorn") };
    const result = await handleRevenueCatWebhook(post({
      id: "e1", type: "TRANSFER", transferred_from: ["__reserved__", "a/b", "x".repeat(129)], transferred_to: ["new"],
    }), deps());
    expect(result.body).toEqual({ status: "ran" });
    expect(fetchCalls).toEqual(["new"]);
    expect((await db.doc("user_entitlements/new").get()).data()?.items).toHaveProperty("sound_foghorn");
  });

  it("one failing user fails the event (RevenueCat retries), after the other user was still synced", async () => {
    subscribers.new = { non_subscriptions: purchase("sound_foghorn") };
    const failOld: RevenueCatDeps["fetchSubscriber"] = async (uid) => {
      fetchCalls.push(uid);
      if (uid === "old") throw Object.assign(new Error("boom"), { code: "rc_http_503" });
      return subscribers[uid] ?? null;
    };
    const event = { id: "e1", type: "TRANSFER", transferred_from: ["old"], transferred_to: ["new"] };
    expect((await handleRevenueCatWebhook(post(event), deps({ fetchSubscriber: failOld }))).status).toBe(500);
    expect((await db.doc("user_entitlements/new").get()).data()?.items).toHaveProperty("sound_foghorn");
  });
});

describe("revenueCatWebhook: all-access and the supporter badge", () => {
  it("turns premium and the badge on while subscribed, and off when it ends", async () => {
    subscribers.u1 = premium(NOW + 30 * DAY);
    await handleRevenueCatWebhook(post({ id: "e1", type: "INITIAL_PURCHASE", app_user_id: "u1" }), deps());
    let entitlements = (await db.doc("user_entitlements/u1").get()).data();
    expect(entitlements?.premium_active).toBe(true);
    expect((entitlements?.premium_expires_at as Timestamp).toMillis()).toBe(NOW + 30 * DAY);
    expect((await db.doc("users/u1").get()).data()?.is_supporter).toBe(true);

    subscribers.u1 = premium(NOW - 1);
    await handleRevenueCatWebhook(post({ id: "e2", type: "EXPIRATION", app_user_id: "u1" }), deps());
    entitlements = (await db.doc("user_entitlements/u1").get()).data();
    expect(entitlements?.premium_active).toBe(false);
    expect(entitlements?.premium_expires_at).toBeNull();
    expect((await db.doc("users/u1").get()).data()?.is_supporter).toBe(false);
  });

  it("writes nothing, and never asks RevenueCat, for a uid with neither a profile nor a mirror (deleted account)", async () => {
    subscribers.gone = premium(NOW + DAY);
    const result = await handleRevenueCatWebhook(post({ id: "e1", type: "RENEWAL", app_user_id: "gone" }), deps());
    expect(result.body).toEqual({ status: "ran" });
    expect((await db.doc("user_entitlements/gone").get()).exists).toBe(false);
    expect((await db.doc("users/gone").get()).exists).toBe(false);
    expect(fetchCalls).toEqual([]); // RevenueCat's GET would re-create the deleted customer
  });

  it("keeps a mirror that exists without a profile up to date, and never creates the profile", async () => {
    await db.doc("user_entitlements/u2").set({ user_id: "u2", items: {}, premium_active: false });
    subscribers.u2 = premium(NOW + DAY);
    await handleRevenueCatWebhook(post({ id: "e1", type: "INITIAL_PURCHASE", app_user_id: "u2" }), deps());
    expect((await db.doc("user_entitlements/u2").get()).data()?.premium_active).toBe(true);
    expect((await db.doc("users/u2").get()).exists).toBe(false);
  });

  it("prod ignores a sandbox subscription; dev counts it", async () => {
    subscribers.u1 = { ...premium(NOW + DAY), subscriptions: { "plus:monthly": { is_sandbox: true } } };
    await handleRevenueCatWebhook(post({ id: "p1", type: "INITIAL_PURCHASE", app_user_id: "u1" }), deps());
    expect((await db.doc("user_entitlements/u1").get()).data()?.premium_active).toBe(false);
    await handleRevenueCatWebhook(post({ id: "d1", type: "INITIAL_PURCHASE", app_user_id: "u1" }), deps({ acceptSandbox: true }));
    expect((await db.doc("user_entitlements/u1").get()).data()?.premium_active).toBe(true);
  });
});
