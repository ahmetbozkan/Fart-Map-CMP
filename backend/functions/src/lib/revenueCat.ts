import { createHash } from "node:crypto";

// Pure RevenueCat logic for revenueCatWebhook (monetization-plumbing chunk 2): event parsing and the entitlement
// mirror (DataContracts.md §3.14). No Firestore or network here, so it is unit-tested directly.

/** The RevenueCat entitlement identifier of the all-access subscription, monthly or annual (ADR-0028). Set up by the owner. */
export const ALL_ACCESS_ENTITLEMENT = "all_access";

/** A subscription with no end date (a RevenueCat promotional lifetime grant): mirrored as this far-future end. */
export const LIFETIME_EXPIRY_MS = Date.UTC(9999, 11, 31);

/** The fields of a webhook event this function reads (RevenueCat webhook API 1.0). */
export interface RevenueCatEvent {
  id: string;
  type: string;
  appUserId: string | null;
  transferredFrom: string[];
  transferredTo: string[];
}

/** One purchase of a one-time product in the subscriber response. */
export interface RcNonSubscription {
  purchase_date?: string;
  is_sandbox?: boolean;
  /** Set if RevenueCat keeps a refunded purchase in the list; such a purchase never counts. */
  refunded_at?: string | null;
}

/** The parts of `GET /v1/subscribers/{app_user_id}` the mirror uses. */
export interface RcSubscriber {
  entitlements?: Record<string, {
    expires_date?: string | null;
    product_identifier?: string;
    /** Play base plan; `subscriptions` is then keyed `"<product_identifier>:<plan>"`. */
    product_plan_identifier?: string | null;
  }>;
  subscriptions?: Record<string, { is_sandbox?: boolean }>;
  non_subscriptions?: Record<string, RcNonSubscription[]>;
}

/** What a store product id grants: one catalog item, or a pack's items. Unknown ids are absent. */
export type CatalogProduct = { kind: "item" } | { kind: "pack"; itemIds: string[] };

/** One entry of `user_entitlements.items`. `grantedAtMs` is kept from an earlier grant when there is one. */
export interface Grant {
  source: string;
  grantedAtMs: number;
}

export interface MirrorInput {
  subscriber: RcSubscriber | null;
  catalog: Map<string, CatalogProduct>;
  existingItems: Record<string, Grant>;
  /** Dev accepts store sandbox purchases; prod mirrors production purchases only (monetization-plumbing decision 7). */
  acceptSandbox: boolean;
  nowMs: number;
}

export interface Mirror {
  items: Record<string, Grant>;
  premiumActive: boolean;
  premiumExpiresAtMs: number | null;
  /** Products the subscriber owns that the catalog doesn't know: logged, never granted (fail closed). */
  unknownProducts: string[];
}

/** Parses a webhook body; null when it isn't a RevenueCat event this function can act on. */
export function parseEvent(body: unknown): RevenueCatEvent | null {
  if (typeof body !== "object" || body === null) return null;
  const event = (body as { event?: unknown }).event;
  if (typeof event !== "object" || event === null) return null;
  const raw = event as Record<string, unknown>;
  if (typeof raw.id !== "string" || raw.id.length === 0 || raw.id.length > 200) return null;
  if (typeof raw.type !== "string" || raw.type.length === 0) return null;
  const ids = (value: unknown): string[] =>
    Array.isArray(value) ? value.filter((id): id is string => typeof id === "string") : [];
  return {
    id: raw.id,
    type: raw.type,
    appUserId: typeof raw.app_user_id === "string" ? raw.app_user_id : null,
    transferredFrom: ids(raw.transferred_from),
    transferredTo: ids(raw.transferred_to),
  };
}

/**
 * A Firebase Auth uid (alphanumeric, up to 128). RevenueCat's app user id is set by the client, so anything else (its
 * anonymous ids, Firestore-reserved `__x__` ids, slashes, control characters) is never used as a document id.
 */
export function isFirebaseUid(id: string): boolean {
  return /^[A-Za-z0-9]{1,128}$/.test(id);
}

/**
 * The users whose mirror an event may change. A TRANSFER moves purchases between accounts (restore on another
 * account, decision 8), so both sides are re-read.
 */
export function affectedUserIds(event: RevenueCatEvent): string[] {
  const ids = [event.appUserId, ...event.transferredFrom, ...event.transferredTo]
    .filter((id): id is string => id !== null && isFirebaseUid(id));
  return [...new Set(ids)];
}

/** The event id as a `function_runs` key: hashed, so distinct ids never collide and the key is a safe doc id. */
export function eventRunKey(eventId: string): string {
  return `revenuecat:${createHash("sha256").update(eventId).digest("hex")}`;
}

/**
 * The entitlement mirror for one user, from the subscriber's current state (never from the event body, so a
 * duplicate or out-of-order event can't corrupt it).
 * - PURCHASE items are rebuilt from one-time purchases: a refunded purchase is gone from the response, so it re-locks.
 * - Items from any other source are kept.
 * - Premium follows the all-access entitlement and its period end.
 */
export function computeMirror(input: MirrorInput): Mirror {
  const { subscriber, catalog, existingItems, acceptSandbox, nowMs } = input;
  const items: Record<string, Grant> = {};
  for (const [itemId, grant] of Object.entries(existingItems)) {
    if (grant.source !== "PURCHASE") items[itemId] = grant;
  }

  const unknownProducts: string[] = [];
  for (const [productId, purchases] of Object.entries(subscriber?.non_subscriptions ?? {})) {
    const counted = (purchases ?? []).filter((purchase) =>
      purchase.refunded_at == null && (acceptSandbox || purchase.is_sandbox === false));
    if (counted.length === 0) continue;
    const product = catalog.get(productId);
    if (!product) {
      unknownProducts.push(productId);
      continue;
    }
    const purchasedAtMs = Math.min(...counted.map((purchase) => parseTime(purchase.purchase_date) ?? nowMs));
    const itemIds = product.kind === "item" ? [productId] : product.itemIds;
    for (const itemId of itemIds) {
      if (items[itemId] && items[itemId].source !== "PURCHASE") continue; // a non-purchase grant stays as it is
      const earlier = existingItems[itemId];
      const grantedAtMs = earlier?.source === "PURCHASE" && earlier.grantedAtMs > 0
        ? earlier.grantedAtMs
        : Math.min(items[itemId]?.grantedAtMs ?? purchasedAtMs, purchasedAtMs);
      items[itemId] = { source: "PURCHASE", grantedAtMs };
    }
  }

  const { premiumActive, premiumExpiresAtMs } = premiumState(subscriber, acceptSandbox, nowMs);
  return { items, premiumActive, premiumExpiresAtMs, unknownProducts };
}

function premiumState(
  subscriber: RcSubscriber | null,
  acceptSandbox: boolean,
  nowMs: number,
): { premiumActive: boolean; premiumExpiresAtMs: number | null } {
  const inactive = { premiumActive: false, premiumExpiresAtMs: null };
  const entitlement = subscriber?.entitlements?.[ALL_ACCESS_ENTITLEMENT];
  if (!entitlement) return inactive;
  if (!acceptSandbox
    && !isProductionPurchase(subscriber, entitlement.product_identifier, entitlement.product_plan_identifier)) {
    return inactive;
  }
  const expiresAtMs = entitlement.expires_date == null ? LIFETIME_EXPIRY_MS : parseTime(entitlement.expires_date);
  if (expiresAtMs === null || expiresAtMs <= nowMs) return inactive;
  return { premiumActive: true, premiumExpiresAtMs: expiresAtMs };
}

/**
 * The product behind an entitlement was bought in production (not the store sandbox). Play subscriptions are keyed
 * `"<subscription id>:<base plan id>"` while the entitlement names the bare id, so both forms match. Unknown or a
 * missing `is_sandbox` = not production (fail closed).
 */
function isProductionPurchase(
  subscriber: RcSubscriber | null,
  productId: string | undefined,
  planId: string | null | undefined,
): boolean {
  if (!productId) return false;
  const subscriptions = Object.entries(subscriber?.subscriptions ?? {})
    .filter(([key]) => key === productId || (planId ? key === `${productId}:${planId}` : key.startsWith(`${productId}:`)));
  if (subscriptions.some(([, subscription]) => subscription.is_sandbox === false)) return true;
  return (subscriber?.non_subscriptions?.[productId] ?? []).some((purchase) => purchase.is_sandbox === false);
}

function parseTime(value: string | null | undefined): number | null {
  if (typeof value !== "string") return null;
  const ms = Date.parse(value);
  return Number.isNaN(ms) ? null : ms;
}
