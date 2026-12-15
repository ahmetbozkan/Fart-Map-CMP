import { Timestamp, type Firestore } from "firebase-admin/firestore";
import { logInfo } from "../lib/log";

/** A silent decline keeps the request showing "Requested" for this long (follow-graph decision 3). */
export const DECLINE_WINDOW_MS = 7 * 24 * 60 * 60 * 1000;

const PAGE_SIZE = 200;

/**
 * Handler behind the hourly `sweepFollowDeclines` job (follow-graph decision 3): every decline marker at least 7 days
 * old is deleted together with its request when that is still PENDING. The requester's "Requested" then resets and
 * they may ask again. A request approved in the meantime stays.
 * - One transaction per marker, so a request approved or re-sent while the sweep runs is judged on its current state.
 * - Idempotent by construction (it only deletes what is due); an overlapping run is harmless.
 * - Logs counts only.
 */
export async function handleSweepFollowDeclines(
  db: Firestore,
  nowMs: number,
): Promise<{ markers: number; requests: number }> {
  const cutoff = Timestamp.fromMillis(nowMs - DECLINE_WINDOW_MS);
  let markers = 0;
  let requests = 0;
  for (;;) {
    const page = await db.collection("follow_declines").where("declined_at", "<=", cutoff).limit(PAGE_SIZE).get();
    if (page.empty) break;
    for (const marker of page.docs) {
      const requestRef = db.doc(`follow_relationships/${marker.id}`);
      const deletedRequest = await db.runTransaction(async (tx) => {
        const request = await tx.get(requestRef);
        tx.delete(marker.ref);
        if (request.exists && request.get("status") === "PENDING") {
          tx.delete(requestRef);
          return true;
        }
        return false;
      });
      markers += 1;
      if (deletedRequest) requests += 1;
    }
    if (page.size < PAGE_SIZE) break;
  }
  logInfo("sweepFollowDeclines_done", { markers, requests });
  return { markers, requests };
}
