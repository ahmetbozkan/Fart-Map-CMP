import { FieldValue, type Firestore } from "firebase-admin/firestore";
import { runOnce, triggerKey } from "../lib/idempotency";
import { logInfo } from "../lib/log";

/** The fields of a `follow_relationships` doc this handler looks at (DataContracts §3.5). */
export type FollowFields = { from_user_id?: unknown; to_user_id?: unknown; status?: unknown } | undefined;

const isActive = (doc: FollowFields): boolean => doc?.status === "APPROVED";

/**
 * How many active follows one write adds: +1 when an edge becomes APPROVED (an instant follow, or an approved
 * request), −1 when an APPROVED edge goes (unfollow, remove follower, block cleanup, account deletion), 0 otherwise.
 * Pending requests never count (follow-graph decision 8).
 */
export function followDelta(before: FollowFields, after: FollowFields): number {
  return (isActive(after) ? 1 : 0) - (isActive(before) ? 1 : 0);
}

const asId = (value: unknown): string | null => (typeof value === "string" && value.length > 0 ? value : null);

/**
 * Handler behind `onFollowWritten` (follow-graph chunk 2): keeps `users/{to}.follower_count` and
 * `users/{from}.following_count` equal to the active follows. Clients can't write those counters (rules), so this is
 * the only writer.
 * - `runOnce` keyed on the event: a redelivery never applies the delta twice.
 * - One transaction reads both profiles and updates the ones that exist: a deleted account's profile is never
 *   recreated, while the other side still gets corrected.
 * - An approval also clears an earlier silent decline of the pair (`follow_declines`), so a later request after an
 *   unfollow isn't hidden by a decline the target already took back. A cancel keeps the marker: cancelling and
 *   re-sending stays inside the 7-day decline window (follow-graph decision 3).
 * - A write that changes no count (a pending request sent or cancelled) returns before claiming a run.
 * - Logs carry the delta and outcome only, never a uid.
 */
export async function handleFollowWritten(
  db: Firestore,
  eventId: string,
  before: FollowFields,
  after: FollowFields,
): Promise<"ran" | "skipped"> {
  const delta = followDelta(before, after);
  if (delta === 0) return "skipped";
  const result = await runOnce(db, triggerKey("onFollowWritten", eventId), async () => {
    const edge = after ?? before;
    const from = asId(edge?.from_user_id);
    const to = asId(edge?.to_user_id);
    if (from === null || to === null) {
      logInfo("follow_counter_bad_edge", {});
      return;
    }
    const fromRef = db.doc(`users/${from}`);
    const toRef = db.doc(`users/${to}`);
    await db.runTransaction(async (tx) => {
      const [fromSnap, toSnap] = await tx.getAll(fromRef, toRef);
      if (fromSnap.exists) tx.update(fromRef, { following_count: FieldValue.increment(delta) });
      if (toSnap.exists) tx.update(toRef, { follower_count: FieldValue.increment(delta) });
      if (delta > 0) tx.delete(db.doc(`follow_declines/${from}_${to}`));
    });
  });
  logInfo("onFollowWritten_done", { delta, result });
  return result;
}
