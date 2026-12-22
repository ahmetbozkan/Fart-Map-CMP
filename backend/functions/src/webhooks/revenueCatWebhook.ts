import { timingSafeEqual } from "node:crypto";
import { FieldValue, Timestamp, type DocumentReference, type Firestore } from "firebase-admin/firestore";
import { errorCode } from "../lib/errors";
import { runOnce } from "../lib/idempotency";
import { logError, logInfo } from "../lib/log";
import {
  affectedUserIds,
  computeMirror,
  eventRunKey,
  parseEvent,
  type CatalogProduct,
  type Grant,
  type RcSubscriber,
} from "../lib/revenueCat";

// RevenueCat → user_entitlements mirror (ADR-0016, ADR-0028; monetization-plumbing chunk 2, DataContracts.md §3.14).
// Each event only says "something changed for these users": the mirror is rebuilt from the RevenueCat REST API, so
// duplicate, late or out-of-order events are harmless.

const RUN_LEASE_MS = 90_000;

export interface WebhookRequest {
  method: string;
  authorization: string | undefined;
  body: unknown;
}

export interface WebhookResponse {
  status: number;
  body: Record<string, unknown>;
}

export interface RevenueCatDeps {
  db: Firestore;
  /** The Authorization header value set on the RevenueCat webhook (Secret Manager). Empty = misconfigured. */
  expectedAuthorization: string;
  /** `GET /v1/subscribers/{uid}`; null when RevenueCat has no such subscriber. */
  fetchSubscriber: (uid: string) => Promise<RcSubscriber | null>;
  acceptSandbox: boolean;
  now?: () => number;
}

export async function handleRevenueCatWebhook(req: WebhookRequest, deps: RevenueCatDeps): Promise<WebhookResponse> {
  if (req.method !== "POST") return { status: 405, body: { error: "method_not_allowed" } };
  if (deps.expectedAuthorization.length === 0) {
    logError("revenuecat_webhook_misconfigured");
    return { status: 503, body: { error: "not_configured" } };
  }
  if (!authorized(req.authorization, deps.expectedAuthorization)) {
    logError("revenuecat_webhook_unauthorized");
    return { status: 401, body: { error: "unauthorized" } };
  }
  const event = parseEvent(req.body);
  if (!event) return { status: 400, body: { error: "invalid_event" } };
  if (event.type === "TEST") return { status: 200, body: { status: "ok" } };

  const uids = affectedUserIds(event);
  if (uids.length === 0) {
    logInfo("revenuecat_event_ignored", { event_type: event.type, reason: "no_firebase_uid" });
    return { status: 200, body: { status: "ignored" } };
  }

  try {
    // A short lease (above the 60 s timeout): if an instance dies mid-sync, RevenueCat's retry re-claims the event
    // instead of being answered "skipped" while the dead claim still holds.
    // Each user is synced on its own, so one failing uid never stops the others; any failure fails the run, and
    // RevenueCat's retry re-syncs all of them (syncing is idempotent).
    const result = await runOnce(deps.db, eventRunKey(event.id), async () => {
      const outcomes = await Promise.allSettled(uids.map((uid) => syncUser(uid, deps)));
      const failed = outcomes.find((outcome): outcome is PromiseRejectedResult => outcome.status === "rejected");
      if (failed) throw failed.reason;
    }, { leaseMs: RUN_LEASE_MS });
    logInfo("revenuecat_event_processed", { event_type: event.type, users: uids.length, result });
    return { status: 200, body: { status: result } };
  } catch (error) {
    // 5xx makes RevenueCat retry; runOnce released the claim, so the retry runs it again.
    logError("revenuecat_event_failed", { event_type: event.type, error: errorCode(error) });
    return { status: 500, body: { error: "sync_failed" } };
  }
}

function authorized(received: string | undefined, expected: string): boolean {
  if (typeof received !== "string") return false;
  const a = Buffer.from(received);
  const b = Buffer.from(expected);
  return a.length === b.length && timingSafeEqual(a, b);
}

/** Rebuilds one user's mirror from RevenueCat's current state and sets their supporter badge to match. */
export async function syncUser(uid: string, deps: RevenueCatDeps): Promise<void> {
  const { db } = deps;
  const now = deps.now ?? Date.now;
  const entitlementsRef = db.collection("user_entitlements").doc(uid);
  const userRef = db.collection("users").doc(uid);
  // Checked before the fetch too: RevenueCat's GET creates an unknown customer, so a late event for a deleted account
  // (its Play subscription keeps renewing) would bring back the record that onAccountDeletionRevenueCat deleted.
  const known = await db.getAll(entitlementsRef, userRef);
  if (!known.some((snap) => snap.exists)) {
    logError("entitlements_sync_skipped", { reason: "no_profile" });
    return;
  }
  // Taken before the fetch: a write from an older fetch never overwrites a newer one (two events for one user racing).
  const fetchedAtMs = now();
  const subscriber = await deps.fetchSubscriber(uid);
  const catalog = await loadCatalog(db, Object.keys(subscriber?.non_subscriptions ?? {}));

  const mirror = await db.runTransaction(async (tx) => {
    const [entitlementsSnap, userSnap] = await Promise.all([tx.get(entitlementsRef), tx.get(userRef)]);
    const lastSync = entitlementsSnap.get("rc_synced_at");
    if (lastSync instanceof Timestamp && lastSync.toMillis() > fetchedAtMs) return { skipped: "stale" as const };
    // No profile and no mirror yet: a deleted account (deleteUserData removed both) or a buyer who never finished
    // onboarding. Writing would leave an orphan doc keyed to a deleted uid, so nothing is written.
    if (!userSnap.exists && !entitlementsSnap.exists) return { skipped: "no_profile" as const };
    const rawItems = rawEntries(entitlementsSnap.get("items"));
    const result = computeMirror({
      subscriber,
      catalog,
      existingItems: readGrants(rawItems),
      acceptSandbox: deps.acceptSandbox,
      nowMs: now(),
    });
    tx.set(entitlementsRef, {
      user_id: uid,
      // A non-purchase grant is written back exactly as stored (its expires_at or any later field included).
      items: Object.fromEntries(Object.entries(result.items).map(([itemId, grant]) => [itemId,
        grant.source === "PURCHASE"
          ? { source: grant.source, granted_at: Timestamp.fromMillis(grant.grantedAtMs) }
          : rawItems[itemId],
      ])),
      premium_active: result.premiumActive,
      premium_expires_at: result.premiumExpiresAtMs === null ? null : Timestamp.fromMillis(result.premiumExpiresAtMs),
      rc_synced_at: Timestamp.fromMillis(fetchedAtMs),
      updated_at: FieldValue.serverTimestamp(),
    });
    // Only an existing profile: a merge here would create a users doc the profile create rule can no longer pass.
    if (userSnap.exists && (userSnap.get("is_supporter") === true) !== result.premiumActive) {
      tx.update(userRef, { is_supporter: result.premiumActive });
    }
    return result;
  });

  if ("skipped" in mirror) {
    // no_profile is an error: a real buyer without a profile would stay unmirrored until their next event.
    (mirror.skipped === "no_profile" ? logError : logInfo)("entitlements_sync_skipped", { reason: mirror.skipped });
    return;
  }
  if (mirror.unknownProducts.length > 0) {
    logError("revenuecat_unknown_products", { products: mirror.unknownProducts });
  }
  logInfo("entitlements_mirrored", {
    items: Object.keys(mirror.items).length,
    premium_active: mirror.premiumActive,
  });
}

/** What each store product grants: product id = catalog `item_id` or `pack_id` (DataContracts.md §3.13/§3.13a). */
async function loadCatalog(db: Firestore, productIds: string[]): Promise<Map<string, CatalogProduct>> {
  const catalog = new Map<string, CatalogProduct>();
  const ids = productIds.filter((id) => id.length > 0 && !id.includes("/"));
  if (ids.length === 0) return catalog;
  const refs: DocumentReference[] = ids.flatMap((id) => [
    db.collection("cosmetic_items").doc(id),
    db.collection("cosmetic_packs").doc(id),
  ]);
  const snaps = await db.getAll(...refs);
  for (const snap of snaps) {
    if (!snap.exists || catalog.has(snap.id)) continue;
    if (snap.ref.parent.id === "cosmetic_items") {
      catalog.set(snap.id, { kind: "item" });
    } else {
      const itemIds = snap.get("item_ids");
      if (Array.isArray(itemIds)) {
        catalog.set(snap.id, { kind: "pack", itemIds: itemIds.filter((id): id is string => typeof id === "string") });
      }
    }
  }
  return catalog;
}

/** The stored `items` map, entries that aren't objects dropped. */
function rawEntries(raw: unknown): Record<string, Record<string, unknown>> {
  if (typeof raw !== "object" || raw === null) return {};
  return Object.fromEntries(Object.entries(raw as Record<string, unknown>)
    .filter((entry): entry is [string, Record<string, unknown>] => typeof entry[1] === "object" && entry[1] !== null));
}

function readGrants(raw: Record<string, Record<string, unknown>>): Record<string, Grant> {
  return Object.fromEntries(Object.entries(raw).map(([itemId, entry]) => [itemId, {
    source: typeof entry.source === "string" ? entry.source : "UNKNOWN",
    grantedAtMs: entry.granted_at instanceof Timestamp ? entry.granted_at.toMillis() : 0,
  }]));
}

/** The real RevenueCat REST call (API v1, secret key). Throws on anything but 200 / 404 so the event is retried. */
export function revenueCatSubscriberFetcher(apiKey: string): (uid: string) => Promise<RcSubscriber | null> {
  return async (uid) => {
    const response = await callSubscriber(apiKey, "GET", uid);
    if (!response) return null;
    const json = (await response.json()) as { subscriber?: RcSubscriber };
    return json.subscriber ?? null;
  };
}

/** Deletes the customer (`DELETE /v1/subscribers/{app_user_id}`); an unknown customer counts as deleted. */
export function revenueCatCustomerDeleter(apiKey: string): (uid: string) => Promise<void> {
  return async (uid) => {
    await callSubscriber(apiKey, "DELETE", uid);
  };
}

/** One RevenueCat v1 subscriber call; null on 404, a coded error on any other failure. */
async function callSubscriber(apiKey: string, method: "GET" | "DELETE", uid: string): Promise<Response | null> {
  // RevenueCat secret keys start with sk_; anything else (empty, the dev placeholder) means not set up yet.
  if (!apiKey.startsWith("sk_")) throw Object.assign(new Error("revenuecat api key missing"), { code: "rc_no_api_key" });
  const response = await fetch(`https://api.revenuecat.com/v1/subscribers/${encodeURIComponent(uid)}`, {
    method,
    headers: { Authorization: `Bearer ${apiKey}`, Accept: "application/json" },
    signal: AbortSignal.timeout(15_000),
  });
  if (response.status === 404) return null;
  if (!response.ok) throw Object.assign(new Error("revenuecat http error"), { code: `rc_http_${response.status}` });
  return response;
}
