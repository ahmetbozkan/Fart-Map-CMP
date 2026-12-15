import type { Firestore } from "firebase-admin/firestore";
import { runOnce, triggerKey } from "../lib/idempotency";
import { logInfo } from "../lib/log";

/**
 * The follow-graph docs between two users, both directions: the edges and the decline markers. The edge deletes
 * fire `onFollowWritten`, which corrects both sides' counts.
 */
export function followPaths(a: string, b: string): string[] {
  return [
    `follow_relationships/${a}_${b}`,
    `follow_relationships/${b}_${a}`,
    `follow_declines/${a}_${b}`,
    `follow_declines/${b}_${a}`,
  ];
}

/**
 * Handler behind `onBlockCreated` (follow-graph decision 4, ADR-0034): a block is mutual in effect, so it deletes
 * follows and pending requests in both directions. Unblocking restores nothing (no handler on delete). The rules
 * already stop new follows and FOLLOWERS reads across a block; this removes what existed before it.
 * - `runOnce` keyed on the event; deleting what's already gone is harmless anyway.
 * - Logs the number of docs removed, never a uid.
 */
export async function handleBlockCreated(
  db: Firestore,
  eventId: string,
  block: { blocker_id?: unknown; blocked_id?: unknown } | undefined,
): Promise<"ran" | "skipped"> {
  let removed = 0;
  const result = await runOnce(db, triggerKey("onBlockCreated", eventId), async () => {
    const blocker = block?.blocker_id;
    const blocked = block?.blocked_id;
    if (typeof blocker !== "string" || typeof blocked !== "string" || blocker === "" || blocked === "") {
      logInfo("block_follow_cleanup_bad_block", {});
      return;
    }
    const refs = followPaths(blocker, blocked).map((path) => db.doc(path));
    const snaps = await db.getAll(...refs);
    const batch = db.batch();
    for (const snap of snaps) {
      if (!snap.exists) continue;
      batch.delete(snap.ref);
      removed += 1;
    }
    if (removed > 0) await batch.commit();
  });
  logInfo("onBlockCreated_done", { removed, result });
  return result;
}
