import { FieldValue, type DocumentData, type Firestore } from "firebase-admin/firestore";
import { logError, logInfo } from "./log";

/** Owner-only `private/location` fields naming the token that paid for each item (DataContracts.md §3.2.1). */
const SLOTS = [
  { tokenField: "avatar_unlock_token_id", itemField: "avatar_id" },
  { tokenField: "sound_unlock_token_id", itemField: "sound_id" },
] as const;

/**
 * Uses up the rewarded-ad tokens a fart was created with, each only if the fart really carries the token's item (ADR-0017, DataContracts.md §3.15). The rules already
 * checked them when the fart was written; this marks them so no later fart passes with the same token. Idempotent, so
 * both the create and the remove trigger may call it. A failure propagates and the trigger retries.
 *
 * A token already used by another fart means the second one was written before this ran for the first. The 60 s log
 * throttle leaves that open only when the trigger is delayed by a minute; it is logged as an error, the fart stays.
 */
export async function consumeUnlockTokens(
  db: Firestore,
  fartId: string,
  fart: DocumentData | undefined,
  location: DocumentData | undefined,
): Promise<void> {
  const author: unknown = fart?.author_user_id;
  if (typeof author !== "string" || author.length === 0 || !location) return;
  for (const { tokenField, itemField } of SLOTS) {
    const tokenId: unknown = location[tokenField];
    if (typeof tokenId !== "string" || !/^[A-Za-z0-9]{1,128}$/.test(tokenId)) continue;
    const ref = db.doc(`rewarded_unlocks/${author}/tokens/${tokenId}`);
    const outcome = await db.runTransaction(async (tx) => {
      const token = await tx.get(ref);
      if (!token.exists) return "missing";
      if (token.get("item_id") !== fart?.[itemField]) return "other_item";
      const usedBy: unknown = token.get("consumed_by_fart_id");
      if (usedBy === fartId) return "already_consumed";
      if (typeof usedBy === "string") return "reused";
      tx.update(ref, { consumed_by_fart_id: fartId, consumed_at: FieldValue.serverTimestamp() });
      return "consumed";
    });
    (outcome === "reused" ? logError : logInfo)("unlock_token_consumption", { fartId, field: tokenField, outcome });
  }
}
