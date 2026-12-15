import type { BulkWriter, DocumentData, Firestore, Query, QueryDocumentSnapshot } from "firebase-admin/firestore";
import { runOnce, triggerKey } from "../lib/idempotency";
import { logInfo } from "../lib/log";
import { followDelta, type FollowFields } from "./followWritten";

/**
 * The per-user Friends list (follow-graph decision 11, DataContracts §3.5b): `users/{follower}/friend_farts/{fartId}`
 * holds a copy of each PUBLIC / FOLLOWERS fart of everyone the user follows. List rules can't check a follow per
 * document, so the Friends map tab and the followed Feed read this owner-only list instead of querying `farts`.
 *
 * A copy carries the map marker's fields only: fuzzed coordinates (ADR-0019), never the private location. Reaction
 * counters are left out on purpose: copying them would rewrite every follower's copy on every reaction; the fart
 * detail sheet reads the live doc (which the per-doc FOLLOWERS rule lets a follower read).
 *
 * Fan-out, backfill and cleanup run as independent, unordered events, so each one re-checks the live state after
 * writing and undoes what no longer holds (a fart hidden or made PRIVATE meanwhile, a follow ended meanwhile).
 */
export const FRIEND_FART_FIELDS = [
  "fart_id", "author_user_id", "public_lat", "public_lng", "coarse_location_key", "timestamp_epoch_ms",
  "avatar_id", "flavor_level", "intensity_value", "visibility_mode", "description_text", "sound_id",
] as const;

/** At most this many of an author's newest eligible farts are copied when someone starts following them. */
export const BACKFILL_LIMIT = 200;

const PAGE_SIZE = 400;
/** Docs per `getAll` when re-checking edges or farts. */
const CHECK_CHUNK = 100;

/**
 * The copy of [fart] for a follower's list, or null when it must not be there: missing, removed, hidden, PRIVATE (or
 * an unknown visibility, which reads as PRIVATE), or an official marker.
 */
export function friendFartProjection(fart: DocumentData | undefined): Record<string, unknown> | null {
  if (fart === undefined) return null;
  if (fart.is_removed === true || fart.is_hidden === true || fart.is_official === true) return null;
  if (fart.visibility_mode !== "PUBLIC" && fart.visibility_mode !== "FOLLOWERS") return null;
  if (typeof fart.author_user_id !== "string" || fart.author_user_id === "") return null;
  const copy: Record<string, unknown> = {};
  for (const field of FRIEND_FART_FIELDS) {
    if (fart[field] !== undefined) copy[field] = fart[field];
  }
  return copy;
}

function sameProjection(a: Record<string, unknown> | null, b: Record<string, unknown> | null): boolean {
  if (a === null || b === null) return a === b;
  return FRIEND_FART_FIELDS.every((field) => JSON.stringify(a[field]) === JSON.stringify(b[field]));
}

/**
 * A BulkWriter whose failed writes are counted: `close()` alone resolves even when single writes fail. [done] throws
 * when any failed, so `runOnce` releases the claim and the retry rewrites (all writes here are idempotent).
 */
function trackedWriter(db: Firestore): { writer: BulkWriter; track: (op: Promise<unknown>) => void; done: () => Promise<void> } {
  const writer = db.bulkWriter();
  const outcomes: Promise<boolean>[] = [];
  return {
    writer,
    // A handler is attached at once, so a failing write is never an unhandled rejection.
    track: (op) => outcomes.push(op.then(() => true, () => false)),
    done: async () => {
      await writer.close();
      const failed = (await Promise.all(outcomes)).filter((ok) => !ok).length;
      if (failed > 0) throw new Error(`friend_farts_writes_failed: ${failed}`);
    },
  };
}

/** Deletes every doc [query] matches, a page at a time (the query must not match a deleted doc again). */
async function deleteAll(db: Firestore, query: Query): Promise<number> {
  let deleted = 0;
  for (;;) {
    const page = await query.select().limit(PAGE_SIZE).get();
    if (page.empty) return deleted;
    const { writer, track, done } = trackedWriter(db);
    page.docs.forEach((doc) => track(writer.delete(doc.ref)));
    await done();
    deleted += page.size;
    if (page.size < PAGE_SIZE) return deleted;
  }
}

/** Calls [each] with every page of the author's active followers. */
async function forEachFollowerPage(
  db: Firestore,
  authorId: string,
  each: (followerIds: string[]) => Promise<void>,
): Promise<void> {
  let last: QueryDocumentSnapshot | undefined;
  for (;;) {
    let query = db.collection("follow_relationships")
      .where("to_user_id", "==", authorId)
      .where("status", "==", "APPROVED")
      .orderBy("from_user_id")
      .limit(PAGE_SIZE);
    if (last !== undefined) query = query.startAfter(last);
    const page = await query.get();
    if (page.empty) return;
    await each(page.docs.map((doc) => doc.get("from_user_id") as string).filter((id) => typeof id === "string"));
    if (page.size < PAGE_SIZE) return;
    last = page.docs[page.docs.length - 1];
  }
}

const copiesOf = (db: Firestore, fartId: string) => db.collectionGroup("friend_farts").where("fart_id", "==", fartId);

/** Of [followers], the ones whose follow of [authorId] is no longer APPROVED. */
async function endedFollows(db: Firestore, followers: string[], authorId: string): Promise<string[]> {
  const ended: string[] = [];
  for (let i = 0; i < followers.length; i += CHECK_CHUNK) {
    const chunk = followers.slice(i, i + CHECK_CHUNK);
    const edges = await db.getAll(...chunk.map((id) => db.doc(`follow_relationships/${id}_${authorId}`)));
    edges.forEach((edge, index) => {
      if (!edge.exists || edge.get("status") !== "APPROVED") ended.push(chunk[index]);
    });
  }
  return ended;
}

/**
 * Handler behind `onFartWrittenFriends`: keeps every follower's copy of a fart in step with it.
 * - A write that changes none of the copied fields (a reaction counter, a report count) does nothing.
 * - The live fart decides (events arrive unordered): eligible → its copy is written for every current active
 *   follower; not eligible (removed, hidden, PRIVATE, deleted) → every copy is deleted, whoever holds it.
 * - After writing, the fart and the followers' edges are read again: a fart that changed meanwhile is written again
 *   or its copies deleted; a follower whose follow ended meanwhile loses the copy.
 * - `runOnce` keyed on the event. Logs counts only.
 */
export async function handleFartWrittenFriends(
  db: Firestore,
  eventId: string,
  fartId: string,
  before: DocumentData | undefined,
  after: DocumentData | undefined,
): Promise<"ran" | "skipped"> {
  if (sameProjection(friendFartProjection(before), friendFartProjection(after))) return "skipped";
  let written = 0;
  let deleted = 0;
  const result = await runOnce(db, triggerKey("onFartWrittenFriends", eventId), async () => {
    const fartRef = db.doc(`farts/${fartId}`);
    let copy = friendFartProjection((await fartRef.get()).data());
    // At most a few rounds: each one only repeats when the fart changed while the previous round was writing.
    for (let round = 0; round < 3 && copy !== null; round += 1) {
      const target = copy;
      const authorId = target.author_user_id as string;
      const { writer, track, done } = trackedWriter(db);
      const reached: string[] = [];
      await forEachFollowerPage(db, authorId, async (followers) => {
        for (const follower of followers) {
          track(writer.set(db.doc(`users/${follower}/friend_farts/${fartId}`), target));
          reached.push(follower);
        }
      });
      await done();
      written += reached.length;
      for (const follower of await endedFollows(db, reached, authorId)) {
        await db.doc(`users/${follower}/friend_farts/${fartId}`).delete();
        deleted += 1;
      }
      const live = friendFartProjection((await fartRef.get()).data());
      if (sameProjection(live, target)) return;
      copy = live;
    }
    if (copy === null) deleted += await deleteAll(db, copiesOf(db, fartId));
  });
  logInfo("onFartWrittenFriends_done", { fartId, written, deleted, result });
  return result;
}

/**
 * Handler behind `onFollowWrittenFriends`: a new active follow copies the author's newest [BACKFILL_LIMIT] eligible
 * farts into the follower's list; an ended one (unfollow, removed follower, block, account deletion) deletes the
 * follower's copies of that author. Pending requests change nothing.
 * - After a backfill, the edge and each copied fart are read again: an ended follow deletes the copies, a fart
 *   hidden or made PRIVATE meanwhile loses its copy.
 * - `runOnce` keyed on the event. Logs counts only.
 */
export async function handleFollowWrittenFriends(
  db: Firestore,
  eventId: string,
  before: FollowFields,
  after: FollowFields,
): Promise<"ran" | "skipped"> {
  const delta = followDelta(before, after);
  if (delta === 0) return "skipped";
  const edge = after ?? before;
  const follower = edge?.from_user_id;
  const author = edge?.to_user_id;
  if (typeof follower !== "string" || typeof author !== "string" || follower === "" || author === "") {
    logInfo("follow_friends_bad_edge", {});
    return "skipped";
  }
  let count = 0;
  const result = await runOnce(db, triggerKey("onFollowWrittenFriends", eventId), async () => {
    const authorCopies = db.collection(`users/${follower}/friend_farts`).where("author_user_id", "==", author);
    if (delta < 0) {
      count = await deleteAll(db, authorCopies);
      // A re-follow whose backfill ran before this late unfollow event: copy again (the edge decides).
      if ((await endedFollows(db, [follower], author)).length === 0) count = await backfill(db, follower, author);
      return;
    }
    count = await backfill(db, follower, author);
  });
  logInfo("onFollowWrittenFriends_done", { delta, count, result });
  return result;
}

/**
 * Copies the author's newest [BACKFILL_LIMIT] eligible farts into the follower's list, then reconciles: an ended
 * follow deletes them again, a fart hidden or made PRIVATE meanwhile loses its copy. Returns the copies kept.
 */
async function backfill(db: Firestore, follower: string, author: string): Promise<number> {
  const list = db.collection(`users/${follower}/friend_farts`);
  const authorCopies = list.where("author_user_id", "==", author);
  // Eligible farts only, so PRIVATE and hidden ones don't use up the backfill (index in firestore.indexes.json).
  const farts = await db.collection("farts")
    .where("author_user_id", "==", author)
    .where("is_hidden", "==", false)
    .where("is_removed", "==", false)
    .where("visibility_mode", "in", ["PUBLIC", "FOLLOWERS"])
    .orderBy("timestamp_epoch_ms", "desc")
    .limit(BACKFILL_LIMIT)
    .get();
  const { writer, track, done } = trackedWriter(db);
  const copied: string[] = [];
  for (const fart of farts.docs) {
    const copy = friendFartProjection(fart.data());
    if (copy === null) continue;
    track(writer.set(list.doc(fart.id), copy));
    copied.push(fart.id);
  }
  await done();

  if ((await endedFollows(db, [follower], author)).length > 0) {
    await deleteAll(db, authorCopies);
    return 0;
  }
  let kept = copied.length;
  for (let i = 0; i < copied.length; i += CHECK_CHUNK) {
    const ids = copied.slice(i, i + CHECK_CHUNK);
    const live = await db.getAll(...ids.map((id) => db.doc(`farts/${id}`)));
    for (const snap of live) {
      if (friendFartProjection(snap.data()) === null) {
        await list.doc(snap.id).delete();
        kept -= 1;
      }
    }
  }
  return kept;
}
