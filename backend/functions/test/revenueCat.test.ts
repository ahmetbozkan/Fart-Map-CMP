import { describe, expect, it } from "vitest";
import {
  ALL_ACCESS_ENTITLEMENT,
  LIFETIME_EXPIRY_MS,
  affectedUserIds,
  computeMirror,
  eventRunKey,
  isFirebaseUid,
  parseEvent,
  type CatalogProduct,
  type Grant,
  type MirrorInput,
  type RcSubscriber,
} from "../src/lib/revenueCat";

const NOW = Date.UTC(2026, 11, 21, 12);
const DAY = 24 * 60 * 60 * 1000;
const iso = (ms: number) => new Date(ms).toISOString();

const catalog = new Map<string, CatalogProduct>([
  ["avatar_gas_monarch", { kind: "item" }],
  ["sound_foghorn", { kind: "item" }],
  ["pack_royal_court", { kind: "pack", itemIds: ["avatar_gas_monarch", "avatar_wind_wizard"] }],
]);

const mirror = (subscriber: RcSubscriber | null, overrides: Partial<MirrorInput> = {}) =>
  computeMirror({ subscriber, catalog, existingItems: {}, acceptSandbox: false, nowMs: NOW, ...overrides });

const bought = (productId: string, atMs: number, sandbox = false): RcSubscriber["non_subscriptions"] => ({
  [productId]: [{ purchase_date: iso(atMs), is_sandbox: sandbox }],
});

const subscribed = (expiresMs: number | null, sandbox = false): RcSubscriber => ({
  entitlements: { [ALL_ACCESS_ENTITLEMENT]: { expires_date: expiresMs === null ? null : iso(expiresMs), product_identifier: "plus:monthly" } },
  subscriptions: { "plus:monthly": { is_sandbox: sandbox } },
});

describe("parseEvent", () => {
  it("reads id, type, app user id and transfer lists", () => {
    expect(parseEvent({
      api_version: "1.0",
      event: { id: "e1", type: "TRANSFER", app_user_id: "u1", transferred_from: ["a", 7], transferred_to: ["b"] },
    })).toEqual({ id: "e1", type: "TRANSFER", appUserId: "u1", transferredFrom: ["a"], transferredTo: ["b"] });
  });

  it("rejects bodies without an event, an id or a type", () => {
    expect(parseEvent(null)).toBeNull();
    expect(parseEvent("x")).toBeNull();
    expect(parseEvent({})).toBeNull();
    expect(parseEvent({ event: { type: "RENEWAL" } })).toBeNull();
    expect(parseEvent({ event: { id: "", type: "RENEWAL" } })).toBeNull();
    expect(parseEvent({ event: { id: "e1" } })).toBeNull();
    expect(parseEvent({ event: { id: "x".repeat(201), type: "RENEWAL" } })).toBeNull();
  });
});

describe("affectedUserIds", () => {
  it("drops RevenueCat anonymous ids and unsafe document ids, and de-duplicates", () => {
    expect(isFirebaseUid("$RCAnonymousID:abc")).toBe(false);
    expect(isFirebaseUid("a/b")).toBe(false);
    expect(isFirebaseUid("..")).toBe(false);
    expect(isFirebaseUid("__reserved__")).toBe(false);
    expect(isFirebaseUid("ab\ncd")).toBe(false);
    expect(isFirebaseUid("")).toBe(false);
    expect(isFirebaseUid("x".repeat(129))).toBe(false);
    expect(isFirebaseUid("kq7TfIQ0vXbS1")).toBe(true);
    expect(affectedUserIds({
      id: "e", type: "TRANSFER", appUserId: "u2", transferredFrom: ["u1", "$RCAnonymousID:z"], transferredTo: ["u2"],
    })).toEqual(["u2", "u1"]);
    expect(affectedUserIds({ id: "e", type: "TRANSFER", appUserId: null, transferredFrom: ["u1"], transferredTo: [] }))
      .toEqual(["u1"]);
  });
});

describe("eventRunKey", () => {
  it("is a hashed, safe document id, distinct for ids that differ only in punctuation", () => {
    expect(eventRunKey("CD489E0E-5D44/x y")).toMatch(/^revenuecat:[0-9a-f]{64}$/);
    expect(eventRunKey("a/b")).not.toBe(eventRunKey("a_b"));
    expect(eventRunKey("e1")).toBe(eventRunKey("e1"));
  });
});

describe("computeMirror: purchases", () => {
  it("grants a bought item and each item of a bought pack, at the purchase time", () => {
    const result = mirror({
      non_subscriptions: { ...bought("sound_foghorn", NOW - DAY), ...bought("pack_royal_court", NOW - 2 * DAY) },
    });
    expect(result.items).toEqual({
      sound_foghorn: { source: "PURCHASE", grantedAtMs: NOW - DAY },
      avatar_gas_monarch: { source: "PURCHASE", grantedAtMs: NOW - 2 * DAY },
      avatar_wind_wizard: { source: "PURCHASE", grantedAtMs: NOW - 2 * DAY },
    });
    expect(result.unknownProducts).toEqual([]);
  });

  it("an item bought alone and in a pack keeps the earliest time", () => {
    const result = mirror({
      non_subscriptions: { ...bought("avatar_gas_monarch", NOW - DAY), ...bought("pack_royal_court", NOW - 3 * DAY) },
    });
    expect(result.items.avatar_gas_monarch.grantedAtMs).toBe(NOW - 3 * DAY);
  });

  it("drops a purchase that is gone from RevenueCat (refund) and keeps other sources", () => {
    const existingItems: Record<string, Grant> = {
      sound_foghorn: { source: "PURCHASE", grantedAtMs: NOW - DAY },
      avatar_earned: { source: "EARNED", grantedAtMs: NOW - 5 * DAY },
    };
    expect(mirror({ non_subscriptions: {} }, { existingItems }).items).toEqual({
      avatar_earned: { source: "EARNED", grantedAtMs: NOW - 5 * DAY },
    });
  });

  it("keeps the first grant time across re-syncs, and never overrides a non-purchase grant", () => {
    const existingItems: Record<string, Grant> = {
      sound_foghorn: { source: "PURCHASE", grantedAtMs: NOW - 10 * DAY },
      avatar_gas_monarch: { source: "EARNED", grantedAtMs: NOW - 20 * DAY },
    };
    const result = mirror({
      non_subscriptions: { ...bought("sound_foghorn", NOW - DAY), ...bought("avatar_gas_monarch", NOW - DAY) },
    }, { existingItems });
    expect(result.items.sound_foghorn).toEqual({ source: "PURCHASE", grantedAtMs: NOW - 10 * DAY });
    expect(result.items.avatar_gas_monarch).toEqual({ source: "EARNED", grantedAtMs: NOW - 20 * DAY });
  });

  it("never grants a product the catalog doesn't know, and reports it", () => {
    const result = mirror({ non_subscriptions: bought("avatar_mystery", NOW) });
    expect(result.items).toEqual({});
    expect(result.unknownProducts).toEqual(["avatar_mystery"]);
  });

  it("ignores sandbox purchases in prod and counts them on dev", () => {
    const subscriber = { non_subscriptions: bought("sound_foghorn", NOW, true) };
    expect(mirror(subscriber).items).toEqual({});
    expect(mirror(subscriber, { acceptSandbox: true }).items).toHaveProperty("sound_foghorn");
  });

  it("never counts a purchase marked refunded, even if RevenueCat keeps it in the list", () => {
    const subscriber = { non_subscriptions: { sound_foghorn: [{ purchase_date: iso(NOW), is_sandbox: false, refunded_at: iso(NOW) }] } };
    expect(mirror(subscriber).items).toEqual({});
  });

  it("treats a purchase without is_sandbox as sandbox in prod (fail closed)", () => {
    expect(mirror({ non_subscriptions: { sound_foghorn: [{ purchase_date: iso(NOW) }] } }).items).toEqual({});
  });

  it("an unknown subscriber (404) owns nothing and has no premium", () => {
    expect(mirror(null)).toEqual({ items: {}, premiumActive: false, premiumExpiresAtMs: null, unknownProducts: [] });
  });
});

describe("computeMirror: all-access subscription", () => {
  it("is active until its period end", () => {
    expect(mirror(subscribed(NOW + DAY))).toMatchObject({ premiumActive: true, premiumExpiresAtMs: NOW + DAY });
  });

  it("is off once the period has ended, or without the entitlement", () => {
    expect(mirror(subscribed(NOW - 1))).toMatchObject({ premiumActive: false, premiumExpiresAtMs: null });
    expect(mirror({ entitlements: {} })).toMatchObject({ premiumActive: false, premiumExpiresAtMs: null });
  });

  it("maps a lifetime grant (no end date) to the far-future end the rules can check", () => {
    expect(mirror(subscribed(null))).toMatchObject({ premiumActive: true, premiumExpiresAtMs: LIFETIME_EXPIRY_MS });
  });

  it("finds a Play subscription keyed by base plan (subId:basePlanId) in prod", () => {
    const play = (sandbox: boolean | undefined, plan: string | null = "monthly"): RcSubscriber => ({
      entitlements: { [ALL_ACCESS_ENTITLEMENT]: { expires_date: iso(NOW + DAY), product_identifier: "plus", product_plan_identifier: plan } },
      subscriptions: { "plus:monthly": sandbox === undefined ? {} : { is_sandbox: sandbox } },
    });
    expect(mirror(play(false)).premiumActive).toBe(true);
    expect(mirror(play(false, null)).premiumActive).toBe(true); // no plan id given: any plan of the product
    expect(mirror(play(true)).premiumActive).toBe(false);
    expect(mirror(play(undefined)).premiumActive).toBe(false); // is_sandbox missing: fail closed
    expect(mirror(play(false, "yearly")).premiumActive).toBe(false); // a different plan's record doesn't count
  });

  it("ignores a sandbox subscription in prod and counts it on dev", () => {
    expect(mirror(subscribed(NOW + DAY, true)).premiumActive).toBe(false);
    expect(mirror(subscribed(NOW + DAY, true), { acceptSandbox: true }).premiumActive).toBe(true);
  });

  it("does not grant purchased items when it lapses, and keeps bought ones", () => {
    const result = mirror({ ...subscribed(NOW - DAY), non_subscriptions: bought("sound_foghorn", NOW - 2 * DAY) });
    expect(result.premiumActive).toBe(false);
    expect(Object.keys(result.items)).toEqual(["sound_foghorn"]);
  });
});
