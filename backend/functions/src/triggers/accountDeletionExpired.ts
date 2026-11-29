import type { Firestore } from "firebase-admin/firestore";
import { deleteUserData, type DeletionCounts } from "../callables/deleteAccount";
import { runOnce, triggerKey } from "../lib/idempotency";
import { logInfo } from "../lib/log";

/**
 * Handler behind `onAccountDeletionExpired` (STORY-01-07-03): when Firestore TTL deletes an `account_deletions/{uid}`
 * marker, every ID token of the deleted user has expired, so this second data pass catches anything written in that
 * window (another signed-in device, a write that raced the deletion). Firebase never reuses a uid, so no live account
 * can be hit. `runOnce` keyed on the event; the pass itself is idempotent too. Logs carry counts only, never the uid.
 */
export async function handleAccountDeletionExpired(
  db: Firestore,
  eventId: string,
  uid: string,
): Promise<"ran" | "skipped"> {
  let counts: DeletionCounts | undefined;
  const result = await runOnce(db, triggerKey("onAccountDeletionExpired", eventId), async () => {
    counts = await deleteUserData(db, uid);
  });
  logInfo("account_deletion_swept", { result, ...counts });
  return result;
}
