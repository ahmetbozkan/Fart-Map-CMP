import type { DocumentSnapshot, Timestamp } from "firebase-admin/firestore";

/** Device docs one user may keep and one push may target (STORY-01-08-03). */
export const MAX_DEVICES_PER_USER = 10;

/** FCM error codes that mean the token is dead; anything else keeps the doc. */
export const STALE_TOKEN_CODES: ReadonlySet<string> = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
]);

/** The Android channel created by the app (STORY-01-08-06). */
export const REACTIONS_CHANNEL_ID = "reactions";

/** The app's low-importance channel for the quiet "+N more" update (fart-detail decision 13): no sound, no peek. */
export const REACTIONS_QUIET_CHANNEL_ID = "reactions_quiet";

/** The app's channels for follow pushes (follow-graph decision 5); the quiet one carries the "and N others" update. */
export const FOLLOWS_CHANNEL_ID = "follows";
export const FOLLOWS_QUIET_CHANNEL_ID = "follows_quiet";

/** After the push that buzzes, later reactions on the same fart only update it quietly for this long. */
export const PUSH_WINDOW_MS = 60 * 60 * 1000;

/** How long a reaction push stays worth delivering (FCM TTL, APNs expiration, stale-event skip). */
export const PUSH_TTL_MS = 24 * 60 * 60 * 1000;

/** The subset of firebase-admin's MulticastMessage this app sends (kept structural so tests need no FCM). */
export interface ReactionMessage {
  tokens: string[];
  notification: { title: string; body: string };
  data: { notification_type: "reaction"; fart_id: string; link: string };
  android: { collapseKey: string; ttl: number; notification: { channelId: string; tag: string } };
  apns: {
    headers: { "apns-collapse-id": string; "apns-expiration": string };
    payload: { aps: { sound: string } | { "interruption-level": "passive" } };
  };
}

/** A follow push (follow-graph decision 5): like [ReactionMessage], with a profile or followers link, no fart id. */
export interface FollowMessage {
  tokens: string[];
  notification: { title: string; body: string };
  data: { notification_type: "new_follower" | "follow_request" | "follow_accepted"; link: string };
  android: { collapseKey: string; ttl: number; notification: { channelId: string; tag: string } };
  apns: {
    headers: { "apns-collapse-id": string; "apns-expiration": string };
    payload: { aps: { sound: string } | { "interruption-level": "passive" } };
  };
}

export type PushMessage = ReactionMessage | FollowMessage;

/** The switch in `users/{uid}/private/notification_prefs` that covers a push (settings-safety decision 1). */
export type NotificationSwitch = "reactions" | "follows";

export const notificationPrefsPath = (uid: string): string => `users/${uid}/private/notification_prefs`;

/** Off only when the recipient switched it off: a missing doc or field means on. */
export function switchedOff(prefs: DocumentSnapshot, name: NotificationSwitch): boolean {
  return prefs.get(name) === false;
}

/** One per token, in token order (firebase-admin `SendResponse`, reduced). */
export interface PushSendResult { success: boolean; errorCode?: string }

export type PushSender<M extends PushMessage = ReactionMessage> = (message: M) => Promise<PushSendResult[]>;

// gRPC status codes carried by firebase-admin Firestore errors.
const GRPC_NOT_FOUND = 5;
const GRPC_FAILED_PRECONDITION = 9;

/**
 * Deletes [snap]'s doc only if it is unchanged since it was read (`{ lastUpdateTime: snap.updateTime }`).
 * true = deleted; false = already gone (NOT_FOUND) or changed (FAILED_PRECONDITION); anything else rethrows.
 */
export async function deleteIfUnchanged(snap: DocumentSnapshot): Promise<boolean> {
  if (snap.updateTime === undefined) return false; // read as missing: nothing to delete
  try {
    await snap.ref.delete({ lastUpdateTime: snap.updateTime });
    return true;
  } catch (error) {
    const code = (error as { code?: unknown } | null)?.code;
    if (code === GRPC_NOT_FOUND || code === GRPC_FAILED_PRECONDITION) return false;
    throw error;
  }
}

function updatedAtMillis(snap: DocumentSnapshot): number {
  const value = snap.get("updated_at") as Timestamp | undefined;
  return typeof value?.toMillis === "function" ? value.toMillis() : Number.NEGATIVE_INFINITY;
}

/**
 * Total order for the one-doc-per-token election: newer `updated_at` wins, ties to the lexically greater path;
 * a missing `updated_at` is oldest.
 */
export function newerDevice(a: DocumentSnapshot, b: DocumentSnapshot): DocumentSnapshot {
  const ta = updatedAtMillis(a);
  const tb = updatedAtMillis(b);
  if (ta !== tb) return ta > tb ? a : b;
  return a.ref.path >= b.ref.path ? a : b;
}
