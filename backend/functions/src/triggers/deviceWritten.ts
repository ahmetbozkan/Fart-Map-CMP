import type { DocumentSnapshot, Firestore } from "firebase-admin/firestore";
import { runOnce, triggerKey } from "../lib/idempotency";
import { logError, logInfo } from "../lib/log";
import { deleteIfUnchanged, MAX_DEVICES_PER_USER, newerDevice } from "../lib/push";

/** Most duplicate-token deletes one event may do; residual duplicates are settled by later writes. */
export const DUPLICATE_CLEANUP_LIMIT = 20;

export type DeviceOutcome = "skipped_deleted" | "skipped_duplicate" | "skipped_missing" | "noop" | "cleaned";

/** True for `users/{uid}/devices/{id}`: the only shape this cleanup may delete. */
function isUserDevice(snap: DocumentSnapshot): boolean {
  return USER_DEVICE_PATH.test(snap.ref.path);
}

const USER_DEVICE_PATH = /^users\/[^/]+\/devices\/[^/]+$/;

/**
 * Handler behind `onDeviceWritten` (STORY-01-08-03, DataContracts §3.16): keeps one device doc per FCM token and at
 * most [MAX_DEVICES_PER_USER] docs per user.
 * - Election on every non-delete write: the docs holding exactly the written token (any uid, any device id, the
 *   written one included) keep the newest `updated_at` (ties to the greater path); the others are deleted with an
 *   `updateTime` precondition, at most [DUPLICATE_CLEANUP_LIMIT] per event. Every trigger applies the same order,
 *   so they converge.
 * - Cap: beyond the newest [MAX_DEVICES_PER_USER] of the user, the oldest docs are deleted.
 * - `runOnce` on the event id; errors other than "already gone / changed" propagate (retrying hygiene is harmless).
 * - Logs carry counts and outcomes only: no uid, device id or token.
 */
export async function handleDeviceWritten(
  db: Firestore,
  eventId: string,
  uid: string,
  deviceId: string,
  after: { fcm_token?: unknown } | undefined,
): Promise<DeviceOutcome> {
  if (after === undefined) {
    logInfo("onDeviceWritten_done", { outcome: "skipped_deleted" });
    return "skipped_deleted";
  }
  let outcome: DeviceOutcome = "skipped_duplicate";
  await runOnce(db, triggerKey("onDeviceWritten", eventId), async () => {
    try {
      outcome = await cleanDevices(db, uid, deviceId);
    } catch (error) {
      // Firestore messages can carry `users/{uid}/devices/{id}`, so only the code leaves this function.
      const code = (error as { code?: unknown } | null)?.code;
      const safeCode = typeof code === "string" || typeof code === "number" ? code : "unknown";
      logError("push_device_cleanup_failed", { code: safeCode });
      throw new Error(`push_device_cleanup_failed: ${String(safeCode)}`);
    }
  });
  logInfo("onDeviceWritten_done", { outcome });
  return outcome;
}

async function cleanDevices(db: Firestore, uid: string, deviceId: string): Promise<DeviceOutcome> {
  // The event data may be stale: decide on the doc as it is now.
  const own = await db.doc(`users/${uid}/devices/${deviceId}`).get();
  const token = own.get("fcm_token") as unknown;
  if (!own.exists || typeof token !== "string" || token === "") return "skipped_missing";

  const { removed, ownDeleted } = await removeDuplicates(db, own, token);
  const trimmed = ownDeleted ? 0 : await trimToCap(db, uid);
  return removed + trimmed > 0 ? "cleaned" : "noop";
}

async function removeDuplicates(
  db: Firestore,
  own: DocumentSnapshot,
  token: string,
): Promise<{ removed: number; ownDeleted: boolean }> {
  const matches = await db.collectionGroup("devices")
    .where("fcm_token", "==", token)
    .limit(DUPLICATE_CLEANUP_LIMIT + 1)
    .get();
  const candidates = new Map<string, DocumentSnapshot>();
  // Firestore indexes only a string's first 1,500 bytes, so equality is re-checked here.
  for (const doc of matches.docs) {
    if (isUserDevice(doc) && doc.get("fcm_token") === token) candidates.set(doc.ref.path, doc);
  }
  if (!candidates.has(own.ref.path)) candidates.set(own.ref.path, own);
  if (candidates.size < 2) return { removed: 0, ownDeleted: false };

  const winner = [...candidates.values()].reduce(newerDevice);
  let removed = 0;
  let ownDeleted = false;
  let attempts = 0;
  for (const candidate of candidates.values()) {
    if (candidate.ref.path === winner.ref.path) continue;
    if (attempts >= DUPLICATE_CLEANUP_LIMIT) break;
    attempts++;
    if (await deleteIfUnchanged(candidate)) {
      removed++;
      if (candidate.ref.path === own.ref.path) ownDeleted = true;
    } else {
      logInfo("push_duplicate_kept", {});
    }
  }
  if (removed > 0) logInfo("push_token_duplicates_removed", { count: removed });
  return { removed, ownDeleted };
}

async function trimToCap(db: Firestore, uid: string): Promise<number> {
  // Bounded like the duplicate pass: a later write trims whatever is left beyond this read.
  const devices = await db.collection(`users/${uid}/devices`)
    .orderBy("updated_at", "desc")
    .limit(MAX_DEVICES_PER_USER + DUPLICATE_CLEANUP_LIMIT)
    .get();
  let trimmed = 0;
  for (const doc of devices.docs.slice(MAX_DEVICES_PER_USER)) {
    if (await deleteIfUnchanged(doc)) trimmed++;
  }
  if (trimmed > 0) logInfo("push_devices_trimmed", { count: trimmed });
  return trimmed;
}
