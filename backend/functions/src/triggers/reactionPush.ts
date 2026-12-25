import { createHash } from "node:crypto";
import { Timestamp, type Firestore, type QueryDocumentSnapshot } from "firebase-admin/firestore";
import { runOnce } from "../lib/idempotency";
import { logError, logInfo } from "../lib/log";
import {
  deleteIfUnchanged,
  MAX_DEVICES_PER_USER,
  notificationPrefsPath,
  PUSH_TTL_MS,
  PUSH_WINDOW_MS,
  REACTIONS_CHANNEL_ID,
  REACTIONS_QUIET_CHANNEL_ID,
  STALE_TOKEN_CODES,
  switchedOff,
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

/** Body of the quiet update that replaces the push within its window: the newest reaction's title stays. */
export function reactionUpdateBody(extraCount: number): string {
  return extraCount === 1 ? "+1 more. Your fart is having a moment." : `+${extraCount} more. Your fart is having a moment.`;
}

/**
 * `alert` buzzes (the first counted reaction of a window); `update` silently replaces it in the tray with
 * "+N more" (fart-detail decision 13): Android's quiet channel under the same tag, APNs passive under the same id.
 */
export type ReactionPushKind = { kind: "alert" } | { kind: "update"; extraCount: number };

/** APNs caps `apns-collapse-id` at 64 bytes. */
const APNS_COLLAPSE_ID_MAX = 64;

/**
 * The reaction push for [tokens]: a notification message (the OS shows it in the background) whose `data` carries
 * only the type, the fart id and the deep link. A second reaction on the same fart replaces the first in the tray
 * (Android collapse key + tag, APNs collapse id); within the window it does so quietly ([ReactionPushKind]).
 */
export function buildReactionMessage(
  fartId: string,
  type: ReactionType,
  tokens: string[],
  nowMs: number,
  push: ReactionPushKind = { kind: "alert" },
): ReactionMessage {
  const copy = REACTION_COPY[type];
  const quiet = push.kind === "update";
  return {
    tokens,
    notification: { title: copy.title, body: quiet ? reactionUpdateBody(push.extraCount) : copy.body },
    data: { notification_type: "reaction", fart_id: fartId, link: `fartmap://fart/${fartId}` },
    // Android priority is left at FCM's default, which is high for notification messages.
    android: {
      collapseKey: fartId,
      ttl: PUSH_TTL_MS,
      notification: { channelId: quiet ? REACTIONS_QUIET_CHANNEL_ID : REACTIONS_CHANNEL_ID, tag: fartId },
    },
    apns: {
      headers: {
        "apns-collapse-id": fartId.slice(0, APNS_COLLAPSE_ID_MAX),
        "apns-expiration": String(Math.floor((nowMs + PUSH_TTL_MS) / 1000)),
      },
      payload: { aps: quiet ? { "interruption-level": "passive" } : { sound: "default" } },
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

/** `reaction_push_windows` doc id: hashed, so no long client-chosen id hits the doc id limit. */
export function reactionPushWindowId(fartId: string): string {
  return shortHash(fartId);
}

export type PushOutcome =
  | "sent"
  | "updated"
  | "update_failed"
  | "skipped_window"
  | "skipped_duplicate"
  | "skipped_stale"
  | "skipped_type"
  | "skipped_self"
  | "skipped_missing"
  | "skipped_removed"
  | "skipped_hidden"
  | "skipped_blocked"
  | "skipped_switched_off"
  | "skipped_no_devices";

/** The error's `code` (FCM string or gRPC number) if it has one: safe to log, unlike the message. */
export function errorCode(error: unknown): unknown {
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
 * - Nothing while the author has reaction pushes switched off (settings-safety decision 1).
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

  const [blockA, blockB, prefs] = await db.getAll(
    db.doc(`blocks/${author}_${reactorId}`),
    db.doc(`blocks/${reactorId}_${author}`),
    db.doc(notificationPrefsPath(author)),
  );
  if (blockA.exists || blockB.exists) return "skipped_blocked";
  // Before the window, so a reaction nobody is told about never counts towards "+N more".
  if (switchedOff(prefs, "reactions")) return "skipped_switched_off";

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

  const holder = reactionPushKey(fartId, reactorId);
  let push: ReactionPushKind;
  try {
    push = await claimWindow(db, fartId, holder, nowMs);
  } catch (error) {
    // Contention on a hot fart: skip this push rather than churn retries (the reaction itself is counted elsewhere).
    logError("push_window_failed", { code: errorCode(error) });
    return "skipped_window";
  }
  let results: PushSendResult[];
  try {
    results = await send(buildReactionMessage(fartId, type, tokens, nowMs, push));
  } catch (error) {
    const code = errorCode(error);
    if (push.kind === "update") {
      // Quiet updates aren't retried: the count is already kept, and the next update carries the right number.
      logError("push_update_failed", { code });
      return "update_failed";
    }
    // A failed buzz frees its alert slot (the window and its count stay), then propagates: runOnce releases the
    // claim and the redelivery buzzes. Rethrown sanitized, so no SDK message (which might echo a token) is logged.
    await settleAlert(db, fartId, holder, false);
    logError("push_send_failed", { code });
    throw new Error(`push_send_failed: ${String(code)}`);
  }

  // From here nothing may throw: a throw would release the claim and re-send to every device.
  if (push.kind === "alert") await settleAlert(db, fartId, holder, true);
  await cleanupStaleTokens(docs, results);
  logSendResults(type, tokens.length, results, push);
  return push.kind === "update" ? "updated" : "sent";
}

/** How long a delivery holds the window's alert while it sends; after it (a crashed instance) the next one buzzes. */
export const ALERT_LEASE_MS = 60 * 1000;

const windowRef = (db: Firestore, fartId: string) =>
  db.collection("reaction_push_windows").doc(reactionPushWindowId(fartId));

/**
 * Decides whether this delivery buzzes or quietly updates (fart-detail decisions 13–14), in one transaction on the
 * server-only `reaction_push_windows` doc (`expire_at` lets Firestore TTL delete it):
 * - no window, or an expired one: open a window; this delivery holds the alert;
 * - an open window whose alert is not yet sent: buzz if this delivery already holds it (its retry) or the holder's
 *   lease has run out (a crash or a failed send freed it); otherwise count one more and update quietly;
 * - an open window whose alert was sent: count one more and update quietly.
 * [holder] is the hashed runOnce key: no uid is stored.
 */
async function claimWindow(db: Firestore, fartId: string, holder: string, nowMs: number): Promise<ReactionPushKind> {
  const ref = windowRef(db, fartId);
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const openedAt = snap.get("opened_at") as Timestamp | undefined;
    const extra = snap.get("extra_count") as unknown;
    const open = openedAt !== undefined && typeof extra === "number" && nowMs - openedAt.toMillis() < PUSH_WINDOW_MS;
    const lease = { alert_holder: holder, alert_lease_until: Timestamp.fromMillis(nowMs + ALERT_LEASE_MS) };
    if (!open) {
      tx.set(ref, {
        opened_at: Timestamp.fromMillis(nowMs),
        extra_count: 0,
        alerted: false,
        ...lease,
        expire_at: Timestamp.fromMillis(nowMs + PUSH_WINDOW_MS + PUSH_TTL_MS),
      });
      return { kind: "alert" };
    }
    if (snap.get("alerted") !== true) {
      const leaseUntil = snap.get("alert_lease_until") as Timestamp | null | undefined;
      const free = leaseUntil == null || leaseUntil.toMillis() <= nowMs;
      if (snap.get("alert_holder") === holder || free) {
        tx.update(ref, lease);
        return { kind: "alert" };
      }
    }
    const count = (extra as number) + 1;
    tx.update(ref, { extra_count: count });
    return { kind: "update", extraCount: count };
  });
}

/**
 * After this delivery's buzz: [sent] marks the window alerted; a failure frees the alert for the retry. Only while
 * [holder] still holds it. Never throws: if it fails, the lease still runs out and a later reaction buzzes.
 */
async function settleAlert(db: Firestore, fartId: string, holder: string, sent: boolean): Promise<void> {
  const ref = windowRef(db, fartId);
  try {
    await db.runTransaction(async (tx) => {
      if ((await tx.get(ref)).get("alert_holder") !== holder) return;
      tx.update(ref, sent ? { alerted: true, alert_lease_until: null } : { alert_lease_until: null });
    });
  } catch (error) {
    logError("push_window_settle_failed", { code: errorCode(error) });
  }
}

/** Counts and FCM error codes only: a per-token failure (API off, IAM, bad payload) never throws. */
function logSendResults(
  type: ReactionType,
  devices: number,
  results: PushSendResult[],
  push: ReactionPushKind,
): void {
  const failures = results.filter((result) => !result.success);
  const delivered = results.length - failures.length;
  const codes = [...new Set(failures.map((result) => result.errorCode ?? "unknown"))];
  logInfo("reaction_received", { type, devices, delivered, quiet: push.kind === "update" });
  if (delivered === 0) logError("reaction_push_undelivered", { devices, codes });
  else if (failures.length > 0) logInfo("reaction_push_partial", { failed: failures.length, codes });
}

/** Deletes the device docs whose token FCM reported dead, unless they changed meanwhile. Never throws. */
export async function cleanupStaleTokens(docs: QueryDocumentSnapshot[], results: PushSendResult[]): Promise<void> {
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
