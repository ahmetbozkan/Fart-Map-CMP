import { createHash } from "node:crypto";
import { Timestamp, type Firestore } from "firebase-admin/firestore";
import { runOnce } from "../lib/idempotency";
import { logError, logInfo } from "../lib/log";
import {
  FOLLOWS_CHANNEL_ID,
  FOLLOWS_QUIET_CHANNEL_ID,
  MAX_DEVICES_PER_USER,
  notificationPrefsPath,
  PUSH_TTL_MS,
  PUSH_WINDOW_MS,
  switchedOff,
  type FollowMessage,
  type PushSender,
  type PushSendResult,
} from "../lib/push";
import type { FollowFields } from "./followWritten";
import { ALERT_LEASE_MS, cleanupStaleTokens, errorCode } from "./reactionPush";

/**
 * The three follow pushes (follow-graph decision 5):
 * - `new_follower`: someone followed an 18+ user (an instant follow), to the person followed;
 * - `follow_request`: a teen asked to follow a teen, to the teen asked;
 * - `follow_accepted`: a request was approved, to the requester.
 */
export type FollowPushType = "new_follower" | "follow_request" | "follow_accepted";

export interface FollowPush {
  type: FollowPushType;
  /** Who gets the push. */
  recipient: string;
  /** Whose name it shows (the follower, or the one who accepted). */
  actor: string;
  /** The edge status that must still hold when the push goes out. */
  status: "APPROVED" | "PENDING";
}

const asId = (value: unknown): string | null => (typeof value === "string" && value !== "" ? value : null);

/** Which push one follow write sends, if any. Unfollows, removals and cancels send nothing (decision 7). */
export function classifyFollowPush(before: FollowFields, after: FollowFields): FollowPush | null {
  const from = asId(after?.from_user_id);
  const to = asId(after?.to_user_id);
  if (from === null || to === null) return null;
  if (before === undefined && after?.status === "APPROVED") {
    return { type: "new_follower", recipient: to, actor: from, status: "APPROVED" };
  }
  if (before === undefined && after?.status === "PENDING") {
    return { type: "follow_request", recipient: to, actor: from, status: "PENDING" };
  }
  if (before?.status === "PENDING" && after?.status === "APPROVED") {
    return { type: "follow_accepted", recipient: from, actor: to, status: "APPROVED" };
  }
  return null;
}

/** Longest name a push shows; longer ones are cut with an ellipsis. */
const NAME_MAX = 24;
// Control, zero-width and bidi-override characters, which could reorder or hide the rest of the text.
// eslint-disable-next-line no-control-regex -- stripping control characters is the point.
const UNSAFE_CHARS = /[\u0000-\u001f\u007f\u200b-\u200f\u2028-\u202e\u2066-\u2069]/g;

/** A display name safe to put in a notification; "Someone" when there's none. */
export function pushName(raw: unknown): string {
  if (typeof raw !== "string") return "Someone";
  const clean = raw.replace(UNSAFE_CHARS, "").trim();
  if (clean === "") return "Someone";
  const chars = [...clean];
  return chars.length > NAME_MAX ? `${chars.slice(0, NAME_MAX - 1).join("").trimEnd()}…` : clean;
}

/**
 * Product-voice copy (follow-graph decision 5). Display names are public profile fields; nothing else is shown.
 * [name] is null for an anonymous new follower: a 13–17 user following an adult is never named to them (decision 14).
 */
export function followCopy(type: FollowPushType, name: string | null, extraCount = 0): { title: string; body: string } {
  const who = name ?? "Someone";
  switch (type) {
    case "new_follower":
      if (extraCount === 0) {
        return {
          title: "New follower 👀",
          body: name === null ? "Someone new is following you. Keep it smelly." : `${name} is now following you. Keep it smelly.`,
        };
      }
      if (name === null) {
        return { title: "New followers 👀", body: `${extraCount + 1} new people are following you. Fame smells good.` };
      }
      return {
        title: "New followers 👀",
        body: `${name} and ${extraCount} ${extraCount === 1 ? "other" : "others"} are now following you. Fame smells good.`,
      };
    case "follow_request":
      return { title: "Follow request 🙋", body: `${who} wants to follow you.` };
    case "follow_accepted":
      return { title: "You're in 🎉", body: `${who} accepted your follow request.` };
  }
}

const shortHash = (value: string): string => createHash("sha256").update(value).digest("hex").slice(0, 32);

/**
 * The deep link a tap opens: the actor's profile, or the Followers list (requests, and an anonymous follower, whose
 * profile an adult never gets a route to) in other-profiles.
 */
export function followLink(push: FollowPush, anonymous = false): string {
  return push.type === "follow_request" || anonymous ? "fartmap://followers" : `fartmap://user/${push.actor}`;
}

/**
 * The message. New-follower pushes share one tray slot per recipient ("followers"), so a quiet update replaces the
 * buzz; requests and acceptances get one slot per actor (hashed: no uid in a tag).
 */
export function buildFollowMessage(
  push: FollowPush,
  name: string | null,
  tokens: string[],
  nowMs: number,
  extraCount = 0,
): FollowMessage {
  const quiet = extraCount > 0;
  const slot = push.type === "new_follower" ? "followers" : `${push.type}-${shortHash(push.actor).slice(0, 16)}`;
  return {
    tokens,
    notification: followCopy(push.type, name, extraCount),
    data: { notification_type: push.type, link: followLink(push, name === null) },
    android: {
      collapseKey: slot,
      ttl: PUSH_TTL_MS,
      notification: { channelId: quiet ? FOLLOWS_QUIET_CHANNEL_ID : FOLLOWS_CHANNEL_ID, tag: slot },
    },
    apns: {
      headers: { "apns-collapse-id": slot, "apns-expiration": String(Math.floor((nowMs + PUSH_TTL_MS) / 1000)) },
      payload: { aps: quiet ? { "interruption-level": "passive" } : { sound: "default" } },
    },
  };
}

const DAY_MS = 24 * 60 * 60 * 1000;

/**
 * `runOnce` key: one push per type, recipient and actor per UTC day (decision 5: at most one new-follower push per
 * follower per day, so follow/unfollow loops can't spam). Ids are hashed: no uid in `function_runs`.
 */
export function followPushKey(push: FollowPush, eventTimeMs: number): string {
  const day = Math.floor(eventTimeMs / DAY_MS);
  return `onFollowPush:${push.type}:${shortHash(push.recipient)}:${shortHash(push.actor)}:${day}`;
}

export type FollowPushOutcome =
  | "sent"
  | "updated"
  | "update_failed"
  | "skipped_none"
  | "skipped_duplicate"
  | "skipped_stale"
  | "skipped_gone"
  | "skipped_declined"
  | "skipped_blocked"
  | "skipped_switched_off"
  | "skipped_no_devices";

/**
 * Handler behind `onFollowPush`.
 * - Nothing for writes that aren't one of the three pushes.
 * - `runOnce` per type, recipient, actor and day; a send failure throws so `retry: true` redelivers, an event older
 *   than [PUSH_TTL_MS] is dropped.
 * - Skipped when the edge no longer holds (unfollowed or cancelled meanwhile), across a block, and for a request
 *   the target silently declined (its marker still lives, decision 3).
 * - Skipped while the recipient has follow pushes switched off (settings-safety decision 1).
 * - New-follower pushes are batched per recipient for an hour: the first buzzes, later ones quietly update it.
 * - Logs carry the type, counts and outcomes only: never a uid, a name or a token.
 */
export async function handleFollowPush(
  db: Firestore,
  send: PushSender<FollowMessage>,
  before: FollowFields,
  after: FollowFields,
  eventTimeMs: number,
  nowMs: number,
): Promise<FollowPushOutcome> {
  const push = classifyFollowPush(before, after);
  if (push === null) return "skipped_none";
  let outcome: FollowPushOutcome = "skipped_duplicate";
  await runOnce(db, followPushKey(push, eventTimeMs), async () => {
    outcome = await deliver(db, send, push, eventTimeMs, nowMs);
  }, { ttlMs: 2 * DAY_MS });
  logInfo("onFollowPush_done", { type: push.type, outcome });
  return outcome;
}

async function deliver(
  db: Firestore,
  send: PushSender<FollowMessage>,
  push: FollowPush,
  eventTimeMs: number,
  nowMs: number,
): Promise<FollowPushOutcome> {
  if (nowMs - eventTimeMs > PUSH_TTL_MS) return "skipped_stale";

  const from = push.type === "follow_accepted" ? push.recipient : push.actor;
  const to = push.type === "follow_accepted" ? push.actor : push.recipient;
  const [edge, decline, blockA, blockB, actor, actorAccount, prefs] = await db.getAll(
    db.doc(`follow_relationships/${from}_${to}`),
    db.doc(`follow_declines/${from}_${to}`),
    db.doc(`blocks/${from}_${to}`),
    db.doc(`blocks/${to}_${from}`),
    db.doc(`users/${push.actor}`),
    db.doc(`users/${push.actor}/private/account`),
    db.doc(notificationPrefsPath(push.recipient)),
  );
  if (!edge.exists || edge.get("status") !== push.status) return "skipped_gone";
  if (push.type === "follow_request" && decline.exists) return "skipped_declined";
  if (blockA.exists || blockB.exists) return "skipped_blocked";
  // All three follow pushes share one switch. Before the window, so it never counts towards "and N others".
  if (switchedOff(prefs, "follows")) return "skipped_switched_off";

  const devices = await db.collection(`users/${push.recipient}/devices`)
    .orderBy("updated_at", "desc")
    .limit(MAX_DEVICES_PER_USER)
    .get();
  const docs = devices.docs.filter((doc) => {
    const token = doc.get("fcm_token") as unknown;
    return typeof token === "string" && token !== "";
  });
  if (docs.length === 0) return "skipped_no_devices";
  const tokens = docs.map((doc) => doc.get("fcm_token") as string);
  // A new follower who isn't known to be 18+ stays anonymous (decision 14; fails closed on a missing band). Only a
  // new-follower push can reach an adult about a teen: requests and acceptances are teen to teen.
  const anonymous = push.type === "new_follower" && actorAccount.get("age_band") !== "AGE_18_PLUS";
  const name = anonymous ? null : pushName(actor.get("display_name"));
  const holder = followPushKey(push, eventTimeMs);

  let extraCount = 0;
  if (push.type === "new_follower") {
    try {
      extraCount = await claimFollowerWindow(db, push.recipient, holder, nowMs);
    } catch (error) {
      // Thrown so `retry: true` redelivers: a per-recipient window rarely contends, and the push matters.
      const code = errorCode(error);
      logError("follow_push_window_failed", { code });
      throw new Error(`follow_push_window_failed: ${String(code)}`);
    }
  }

  let results: PushSendResult[];
  try {
    results = await send(buildFollowMessage(push, name, tokens, nowMs, extraCount));
  } catch (error) {
    const code = errorCode(error);
    if (extraCount > 0) {
      logError("follow_push_update_failed", { code });
      return "update_failed";
    }
    if (push.type === "new_follower") await settleFollowerAlert(db, push.recipient, holder, false);
    logError("follow_push_send_failed", { type: push.type, code });
    // Sanitized: no SDK message (which might echo a token) reaches the logs through the retry.
    throw new Error(`follow_push_send_failed: ${String(code)}`);
  }

  // From here nothing may throw: a throw would release the claim and re-send.
  if (push.type === "new_follower" && extraCount === 0) await settleFollowerAlert(db, push.recipient, holder, true);
  await cleanupStaleTokens(docs, results);
  const delivered = results.filter((result) => result.success).length;
  logInfo("follow_push_delivered", { type: push.type, devices: tokens.length, delivered, quiet: extraCount > 0 });
  return extraCount > 0 ? "updated" : "sent";
}

const windowRef = (db: Firestore, recipient: string) => db.collection("follow_push_windows").doc(shortHash(recipient));

/**
 * The recipient's new-follower window (DataContracts §3.17c), in one transaction, like the reaction window:
 * - no open window → open one; this delivery holds the buzz (returns 0);
 * - an open window whose buzz isn't sent: buzz if this delivery holds it (its retry) or the holder's lease ran out
 *   (a crash, or a failed send that freed it); otherwise count one more;
 * - an open window whose buzz was sent: count one more and return the count for a quiet "and N others" update.
 * [holder] is the hashed runOnce key.
 */
async function claimFollowerWindow(db: Firestore, recipient: string, holder: string, nowMs: number): Promise<number> {
  const ref = windowRef(db, recipient);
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
      return 0;
    }
    if (snap.get("alerted") !== true) {
      const leaseUntil = snap.get("alert_lease_until") as Timestamp | null | undefined;
      const free = leaseUntil == null || leaseUntil.toMillis() <= nowMs;
      if (snap.get("alert_holder") === holder || free) {
        tx.update(ref, lease);
        return 0;
      }
    }
    const count = (extra as number) + 1;
    tx.update(ref, { extra_count: count });
    return count;
  });
}

/**
 * After this delivery's buzz: [sent] marks the window alerted; a failure frees the buzz for whoever comes next. Only
 * while [holder] still holds it. Never throws: if it fails, the lease still runs out.
 */
async function settleFollowerAlert(db: Firestore, recipient: string, holder: string, sent: boolean): Promise<void> {
  const ref = windowRef(db, recipient);
  try {
    await db.runTransaction(async (tx) => {
      if ((await tx.get(ref)).get("alert_holder") !== holder) return;
      tx.update(ref, sent ? { alerted: true, alert_lease_until: null } : { alert_lease_until: null });
    });
  } catch (error) {
    logError("follow_push_window_settle_failed", { code: errorCode(error) });
  }
}
