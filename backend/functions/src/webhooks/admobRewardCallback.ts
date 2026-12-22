import { Timestamp, type Firestore } from "firebase-admin/firestore";
import { errorCode } from "../lib/errors";
import { logError, logInfo } from "../lib/log";
import {
  TOKEN_WINDOW_MS,
  isFresh,
  isSignatureValid,
  parseCallback,
  splitSignedQuery,
  tokenIdFor,
  type RewardCallback,
} from "../lib/rewardedAds";

// AdMob rewarded-ad callback → one single-use unlock token (ADR-0017; monetization-plumbing chunk 3, DataContracts.md
// §3.15). Google calls this after a completed ad; the client never reports a reward itself.

/** The public key (PEM) for a Google key id; null when Google doesn't publish that id. */
export type VerifierKeyLookup = (keyId: string) => Promise<string | null>;

export interface RewardCallbackDeps {
  db: Firestore;
  verifierKey: VerifierKeyLookup;
  /** Our own rewarded ad units (numeric part). Google signs callbacks for anyone's ad unit, so others don't count. */
  adUnits: Set<string>;
  dailyCap: () => Promise<number>;
  now?: () => number;
}

export interface RewardCallbackRequest {
  method: string;
  /** The query string exactly as received, without the `?`. */
  rawQuery: string;
}

export interface RewardCallbackResponse {
  status: number;
  body: Record<string, unknown>;
}

type IssueOutcome = "issued" | "duplicate" | "capped" | "no_profile" | "not_unlockable";

/**
 * A callback that is genuinely Google's always gets a 200, granted or not: a retry can't change the answer, and
 * AdMob's console "Verify URL" check (no user, foreign ad unit) needs it. A failure on our side answers 500, which
 * Google retries.
 */
export async function handleRewardCallback(
  req: RewardCallbackRequest,
  deps: RewardCallbackDeps,
): Promise<RewardCallbackResponse> {
  if (req.method !== "GET") return { status: 405, body: { error: "method_not_allowed" } };
  const signed = splitSignedQuery(req.rawQuery);
  if (!signed) {
    logInfo("reward_callback_rejected", { reason: "malformed" });
    return { status: 400, body: { error: "invalid_request" } };
  }
  try {
    const key = await deps.verifierKey(signed.keyId);
    if (key === null || !isSignatureValid(signed, key)) {
      logError("reward_callback_rejected", { reason: key === null ? "unknown_key" : "bad_signature" });
      return { status: 403, body: { error: "invalid_signature" } };
    }
    const callback = parseCallback(signed.content);
    const nowMs = (deps.now ?? Date.now)();
    const refusal = refusalOf(callback, deps.adUnits, nowMs);
    if (callback === null || refusal !== null) {
      logError("reward_callback_ignored", { reason: refusal });
      return { status: 200, body: { status: "ignored" } };
    }
    const outcome = await issueToken(callback, nowMs, deps);
    (outcome === "no_profile" || outcome === "not_unlockable" ? logError : logInfo)("reward_callback_done", { outcome });
    return { status: 200, body: { status: outcome } };
  } catch (error) {
    logError("reward_callback_failed", { error: errorCode(error) });
    return { status: 500, body: { error: "internal" } };
  }
}

function refusalOf(callback: RewardCallback | null, adUnits: Set<string>, nowMs: number): string | null {
  if (callback === null) return "unreadable";
  if (!adUnits.has(callback.adUnit)) return "foreign_ad_unit";
  if (!isFresh(callback.timestampMs, nowMs)) return "stale";
  if (callback.userId === null) return "no_user";
  if (callback.itemId === null) return "no_item";
  return null;
}

/**
 * One transaction, so parallel callbacks for a user can't pass the cap together (the query is part of its read set),
 * and a redelivery finds the token it already issued.
 */
async function issueToken(callback: RewardCallback, nowMs: number, deps: RewardCallbackDeps): Promise<IssueOutcome> {
  const { db } = deps;
  const { userId, itemId } = callback;
  if (userId === null || itemId === null) return "not_unlockable";
  const cap = await deps.dailyCap();
  const tokens = db.collection(`rewarded_unlocks/${userId}/tokens`);
  const tokenId = tokenIdFor(callback.transactionId);
  return db.runTransaction(async (tx) => {
    const [existing, profile, item, recent] = await Promise.all([
      tx.get(tokens.doc(tokenId)),
      tx.get(db.doc(`users/${userId}`)),
      tx.get(db.doc(`cosmetic_items/${itemId}`)),
      tx.get(tokens.where("issued_at", ">", Timestamp.fromMillis(nowMs - TOKEN_WINDOW_MS))),
    ]);
    if (existing.exists) return "duplicate";
    // A deleted account must not get data back; the uid is client-sent, so it may also never have existed.
    if (!profile.exists) return "no_profile";
    const unlockable = item.exists && item.get("is_active") === true && item.get("rewarded_unlockable") === true
      && ["AVATAR", "SOUND"].includes(item.get("type"));
    if (!unlockable) return "not_unlockable";
    if (recent.size >= cap) return "capped";
    tx.create(tokens.doc(tokenId), {
      token_id: tokenId,
      item_id: itemId,
      issued_at: Timestamp.fromMillis(nowMs),
      expires_at: Timestamp.fromMillis(nowMs + TOKEN_WINDOW_MS),
      consumed_by_fart_id: null,
    });
    return "issued";
  });
}

const VERIFIER_KEYS_URL = "https://www.gstatic.com/admob/reward/verifier-keys.json";
/** Refreshed after 12 hours; Google forbids using cached keys for more than 24. */
const KEYS_REFRESH_MS = 12 * 60 * 60 * 1000;
const KEYS_MAX_AGE_MS = 24 * 60 * 60 * 1000;
/** Downloads at most this often, also after a failure or for an unknown key id (rotation, or a forged request). */
const KEYS_MIN_REFETCH_MS = 60 * 1000;

/**
 * Google's published keys, cached per instance. While a refresh fails, keys younger than 24 hours keep working; with
 * none it throws (500, Google retries).
 */
export function googleVerifierKeys(
  fetchKeys: () => Promise<unknown> = downloadKeys,
  now: () => number = Date.now,
): VerifierKeyLookup {
  let keys = new Map<string, string>();
  let fetchedAt = Number.NEGATIVE_INFINITY;
  let triedAt = Number.NEGATIVE_INFINITY;
  let pending: Promise<void> | null = null;
  const refresh = async (): Promise<void> => {
    try {
      keys = readKeys(await fetchKeys());
      fetchedAt = now();
    } catch (error) {
      logError("reward_keys_refresh_failed", { error: errorCode(error) });
    } finally {
      pending = null;
    }
  };
  return async (keyId) => {
    const wanted = now() - fetchedAt > KEYS_REFRESH_MS || !keys.has(keyId);
    if (wanted && pending === null && now() - triedAt > KEYS_MIN_REFETCH_MS) {
      triedAt = now();
      pending = refresh();
    }
    if (wanted && pending !== null) await pending;
    if (now() - fetchedAt > KEYS_MAX_AGE_MS) {
      throw Object.assign(new Error("verifier keys unavailable"), { code: "admob_keys_unavailable" });
    }
    return keys.get(keyId) ?? null;
  };
}

async function downloadKeys(): Promise<unknown> {
  const response = await fetch(VERIFIER_KEYS_URL, { signal: AbortSignal.timeout(10_000) });
  if (!response.ok) throw Object.assign(new Error("verifier keys unavailable"), { code: `admob_keys_http_${response.status}` });
  return response.json();
}

function readKeys(body: unknown): Map<string, string> {
  const list = (body as { keys?: unknown } | null)?.keys;
  const keys = new Map<string, string>();
  for (const entry of Array.isArray(list) ? list as { keyId?: unknown; pem?: unknown }[] : []) {
    if ((typeof entry?.keyId === "number" || typeof entry?.keyId === "string") && typeof entry.pem === "string") {
      keys.set(String(entry.keyId), entry.pem);
    }
  }
  if (keys.size === 0) throw Object.assign(new Error("no verifier keys"), { code: "admob_keys_empty" });
  return keys;
}
