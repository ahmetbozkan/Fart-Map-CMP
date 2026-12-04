import { createHash } from "node:crypto";
import type { Firestore, QueryDocumentSnapshot } from "firebase-admin/firestore";
import { runOnce } from "../lib/idempotency";
import { logError, logInfo } from "../lib/log";
import {
  deleteIfUnchanged,
  MAX_DEVICES_PER_USER,
  PUSH_TTL_MS,
  REACTIONS_CHANNEL_ID,
  STALE_TOKEN_CODES,
  type PushSender,
  type PushSendResult,
  type ReactionMessage,
} from "../lib/push";
import { REACTION_TYPES, type ReactionType } from "./reactionWritten";

/** Fixed per-type copy in the product voice: no names, no caption, no place (Backend.md §6b rule 2). */
export const REACTION_COPY: Record<ReactionType, { title: string; body: string }> = {
  DEAD: { title: "Someone's dead 💀", body: "Your fart took them out. Go see the damage." },
  TOXIC: { title: "Toxic! ☣️", body: "Someone rated your fart a biohazard." },
  RIP: { title: "RIP 🪦", body: "Someone paid their respects to your fart." },
  SMELLED: { title: "They smelled it 👃", body: "Your fart reached someone's nose." },
  LEGEND: { title: "Legend status 🏆", body: "Someone thinks your fart is legendary." },
};

/** APNs caps `apns-collapse-id` at 64 bytes. */
const APNS_COLLAPSE_ID_MAX = 64;

/**
 * The reaction push for [tokens]: a notification message (the OS shows it in the background) whose `data` carries
 * only the type, the fart id and the deep link. A second reaction on the same fart replaces the first in the tray
 * (Android collapse key + tag, APNs collapse id).
 */
export function buildReactionMessage(
  fartId: string,
  type: ReactionType,
  tokens: string[],
  nowMs: number,
): ReactionMessage {
  const copy = REACTION_COPY[type];
  return {
    tokens,
    notification: { title: copy.title, body: copy.body },
    data: { notification_type: "reaction", fart_id: fartId, link: `fartmap://fart/${fartId}` },
    // Android priority is left at FCM's default, which is high for notification messages.
    android: {
      collapseKey: fartId,
      ttl: PUSH_TTL_MS,
      notification: { channelId: REACTIONS_CHANNEL_ID, tag: fartId },
    },
    apns: {
      headers: {
        "apns-collapse-id": fartId.slice(0, APNS_COLLAPSE_ID_MAX),
        "apns-expiration": String(Math.floor((nowMs + PUSH_TTL_MS) / 1000)),
      },
      payload: { aps: { sound: "default" } },
    },
  };
}

const shortHash = (value: string): string => createHash("sha256").update(value).digest("hex").slice(0, 32);

/**
 * `runOnce` key per fart and reactor. Both ids are hashed: no uid sits in `function_runs` or logs, and a very long
 * client-chosen fart id can't exceed the 1,500-byte doc id limit (which would fail and retry every delivery).
 */
export function reactionPushKey(fartId: string, reactorId: string): string {
  return `onReactionCreated:${shortHash(fartId)}:${shortHash(reactorId)}`;
}

export type PushOutcome =
  | "sent"
  | "skipped_duplicate"
  | "skipped_stale"
  | "skipped_type"
  | "skipped_self"
  | "skipped_missing"
  | "skipped_removed"
  | "skipped_hidden"
  | "skipped_blocked"
  | "skipped_no_devices";

/** The error's `code` (FCM string or gRPC number) if it has one: safe to log, unlike the message. */
function errorCode(error: unknown): unknown {
  const code = (error as { code?: unknown } | null)?.code;
  return typeof code === "string" || typeof code === "number" ? code : "unknown";
}

function knownType(value: unknown): ReactionType | null {
  return (REACTION_TYPES as readonly unknown[]).includes(value) ? (value as ReactionType) : null;
}

/**
 * Handler behind `onReactionCreated` (NOTIF-01 minimal, STORY-01-08-03): pushes a new reaction to the fart author's
 * newest [MAX_DEVICES_PER_USER] devices.
 * - `runOnce` per fart and reactor: a redelivery or an unreact/re-react never pushes twice.
 * - A send failure throws, so the claim is released and `retry: true` redelivers; an event older than
 *   [PUSH_TTL_MS] is dropped instead of buzzing late.
 * - After a successful send nothing throws: dead tokens are removed best effort.
 * - Logs carry the fart id, counts and outcomes only: never a uid, token or device id.
 */
export async function handleReactionCreated(
  db: Firestore,
  send: PushSender,
  fartId: string,
  reactorId: string,
  reaction: { type?: unknown } | undefined,
  eventTimeMs: number,
  nowMs: number,
): Promise<PushOutcome> {
  const type = knownType(reaction?.type);
  if (type === null) {
    logInfo("onReactionCreated_done", { fartId, outcome: "skipped_type" });
    return "skipped_type";
  }
  let outcome: PushOutcome = "skipped_duplicate";
  await runOnce(db, reactionPushKey(fartId, reactorId), async () => {
    outcome = await deliver(db, send, fartId, reactorId, type, eventTimeMs, nowMs);
  });
  logInfo("onReactionCreated_done", { fartId, outcome });
  return outcome;
}

async function deliver(
  db: Firestore,
  send: PushSender,
  fartId: string,
  reactorId: string,
  type: ReactionType,
  eventTimeMs: number,
  nowMs: number,
): Promise<PushOutcome> {
  if (nowMs - eventTimeMs > PUSH_TTL_MS) return "skipped_stale";

  const fartSnap = await db.doc(`farts/${fartId}`).get();
  if (!fartSnap.exists) return "skipped_missing";
  const fart = fartSnap.data() ?? {};
  if (fart.is_removed === true) return "skipped_removed";
  if (fart.is_hidden === true) return "skipped_hidden";
  const author = fart.author_user_id;
  if (typeof author !== "string" || author === "") return "skipped_missing";
  if (author === reactorId) return "skipped_self";

  const blocks = await db.getAll(db.doc(`blocks/${author}_${reactorId}`), db.doc(`blocks/${reactorId}_${author}`));
  if (blocks.some((snap) => snap.exists)) return "skipped_blocked";

  const devices = await db.collection(`users/${author}/devices`)
    .orderBy("updated_at", "desc")
    .limit(MAX_DEVICES_PER_USER)
    .get();
  const docs = devices.docs.filter((doc) => {
    const token = doc.get("fcm_token") as unknown;
    return typeof token === "string" && token !== "";
  });
  if (docs.length === 0) return "skipped_no_devices";
  const tokens = docs.map((doc) => doc.get("fcm_token") as string);

  // A throw here propagates: runOnce releases the claim and the event is redelivered. It is rethrown sanitized,
  // so no SDK message (which might echo a token) reaches the runtime's unredacted error log.
  let results: PushSendResult[];
  try {
    results = await send(buildReactionMessage(fartId, type, tokens, nowMs));
  } catch (error) {
    const code = errorCode(error);
    logError("push_send_failed", { code });
    throw new Error(`push_send_failed: ${String(code)}`);
  }

  // From here nothing may throw: a throw would release the claim and re-send to every device.
  await cleanupStaleTokens(docs, results);
  logSendResults(type, tokens.length, results);
  return "sent";
}

/** Counts and FCM error codes only: a per-token failure (API off, IAM, bad payload) never throws. */
function logSendResults(type: ReactionType, devices: number, results: PushSendResult[]): void {
  const failures = results.filter((result) => !result.success);
  const delivered = results.length - failures.length;
  const codes = [...new Set(failures.map((result) => result.errorCode ?? "unknown"))];
  logInfo("reaction_received", { type, devices, delivered });
  if (delivered === 0) logError("reaction_push_undelivered", { devices, codes });
  else if (failures.length > 0) logInfo("reaction_push_partial", { failed: failures.length, codes });
}

/** Deletes the device docs whose token FCM reported dead, unless they changed meanwhile. Never throws. */
async function cleanupStaleTokens(docs: QueryDocumentSnapshot[], results: PushSendResult[]): Promise<void> {
  if (results.length !== docs.length) {
    logError("push_result_mismatch", { devices: docs.length, results: results.length });
    return;
  }
  let removed = 0;
  let failed = 0;
  let firstCode: unknown;
  for (const [index, result] of results.entries()) {
    if (result.success || result.errorCode === undefined || !STALE_TOKEN_CODES.has(result.errorCode)) continue;
    try {
      if (await deleteIfUnchanged(docs[index])) removed++;
      else logInfo("push_stale_token_kept", {});
    } catch (error) {
      // Counted and logged once below (code only: messages can carry doc paths); rethrowing would re-send the push.
      failed++;
      firstCode ??= errorCode(error);
    }
  }
  if (failed > 0) logError("push_stale_delete_failed", { count: failed, code: firstCode });
  if (removed > 0) logInfo("push_stale_tokens_removed", { count: removed });
}
