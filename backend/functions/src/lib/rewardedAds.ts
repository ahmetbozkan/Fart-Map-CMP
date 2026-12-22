import { createHash, createPublicKey, verify } from "node:crypto";

// Pure logic for AdMob rewarded-ad server-side verification (SSV): signature check and parsing of the callback
// (ADR-0017; https://developers.google.com/admob/android/ssv). No Firestore here, see webhooks/admobRewardCallback.ts.

/** The cap counts tokens issued in this window, and an unused token stays redeemable as long (decisions 3 and 4). */
export const TOKEN_WINDOW_MS = 24 * 60 * 60 * 1000;
/** Used when Remote Config has no usable value (Monetization.md: at most 3 a day). */
export const DEFAULT_DAILY_CAP = 3;
/** A mistyped Remote Config value can't open the tap beyond this. */
const MAX_DAILY_CAP = 10;
/** Google retries within seconds. An older callback is a replay whose token record may already have expired (TTL). */
const MAX_CALLBACK_AGE_MS = 60 * 60 * 1000;

const ID = /^[A-Za-z0-9_-]{1,128}$/;

export interface SignedCallback {
  /** Exactly what Google signed: the URL-decoded query up to `&signature=`. */
  content: string;
  signature: string;
  keyId: string;
}

export interface RewardCallback {
  transactionId: string;
  adUnit: string;
  timestampMs: number;
  /** Set by the app on the ad request; null when absent or malformed (AdMob's own "Verify URL" test sends neither). */
  userId: string | null;
  itemId: string | null;
}

/** Splits the callback URL's raw query. Null unless it ends in `&signature=…&key_id=…`, as Google always sends it. */
export function splitSignedQuery(rawQuery: string): SignedCallback | null {
  let query: string;
  try {
    query = decodeURIComponent(rawQuery);
  } catch (error) {
    if (error instanceof URIError) return null; // malformed percent-encoding: the caller answers 400 and logs it
    throw error;
  }
  const match = /^(.+)&signature=([A-Za-z0-9_-]+={0,2})&key_id=(\d{1,20})$/s.exec(query);
  return match ? { content: match[1], signature: match[2], keyId: match[3] } : null;
}

/** ECDSA P-256 over SHA-256 with a DER signature in URL-safe base64. A malformed signature is just not valid. */
export function isSignatureValid(callback: SignedCallback, publicKeyPem: string): boolean {
  const key = createPublicKey(publicKeyPem);
  return verify("sha256", Buffer.from(callback.content, "utf8"), key, Buffer.from(callback.signature, "base64url"));
}

/**
 * Reads the fields from the signed content only. A repeated parameter is refused: `custom_data` is chosen by the
 * client, so a decoded `&transaction_id=…` inside it must not pass for the real one. The app sends the item id as
 * `custom_data` and the Firebase uid as `user_id`.
 */
export function parseCallback(content: string): RewardCallback | null {
  const fields = new Map<string, string>();
  for (const pair of content.split("&")) {
    const at = pair.indexOf("=");
    if (at <= 0) return null;
    const name = pair.slice(0, at);
    if (fields.has(name)) return null;
    fields.set(name, pair.slice(at + 1));
  }
  const transactionId = fields.get("transaction_id") ?? "";
  const adUnit = fields.get("ad_unit") ?? "";
  const timestampMs = toEpochMs(fields.get("timestamp") ?? "");
  if (transactionId.length === 0 || transactionId.length > 200 || adUnit.length === 0 || timestampMs === null) return null;
  const userId = fields.get("user_id") ?? "";
  const itemId = fields.get("custom_data") ?? "";
  return {
    transactionId,
    adUnit,
    timestampMs,
    userId: /^[A-Za-z0-9]{1,128}$/.test(userId) ? userId : null,
    itemId: ID.test(itemId) ? itemId : null,
  };
}

/** Google documents milliseconds, but its own example is in microseconds (16 digits), so both are read. */
function toEpochMs(value: string): number | null {
  if (!/^\d{1,16}$/.test(value)) return null;
  const parsed = Number(value);
  return parsed > 1e14 ? Math.floor(parsed / 1000) : parsed;
}

export function isFresh(timestampMs: number, nowMs: number): boolean {
  return Math.abs(nowMs - timestampMs) <= MAX_CALLBACK_AGE_MS;
}

/** The token id is derived from the ad transaction, so a redelivered callback finds its own token. */
export function tokenIdFor(transactionId: string): string {
  return createHash("sha256").update(transactionId).digest("hex");
}

/** 0 switches rewarded unlocks off; anything that isn't a whole number in range falls back to the default. */
export function sanitizeCap(value: unknown): number {
  return typeof value === "number" && Number.isInteger(value) && value >= 0 && value <= MAX_DAILY_CAP
    ? value
    : DEFAULT_DAILY_CAP;
}
